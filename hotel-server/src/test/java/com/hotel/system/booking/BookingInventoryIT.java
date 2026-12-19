package com.hotel.system.booking;

import com.hotel.system.common.BusinessException;
import com.hotel.system.dto.OrderCreateDTO;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.vo.RoomAvailabilityVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 库存一致性集成测试：真实 MySQL + Redis 容器。
 *
 * <p>验证三件事，它们正是「按日库存」模型存在的理由：
 * <ol>
 *   <li>并发下单不超卖（200 线程抢 10 间房，只能成功 10 单）</li>
 *   <li>不同日期互不影响（某天满房不影响其他日期）</li>
 *   <li>取消后库存精确归还（按 order_room_hold 逐日回滚）</li>
 * </ol>
 *
 * <p>前置：本机 Docker 处于运行状态（Testcontainers 需要拉取 mysql:8.0 / redis:7-alpine）。
 */
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@SpringBootTest
class BookingInventoryIT {

    /** 每个测试用例自建的房型容量 */
    private static final int CAPACITY = 10;
    /** 并发线程数：远大于容量，用来制造「抢」的场景 */
    private static final int THREADS = 200;

    private static final AtomicInteger SEQ = new AtomicInteger();

    private static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
                    .withDatabaseName("hotel_db")
                    .withUsername("hotel")
                    .withPassword("hotel")
                    .withUrlParam("allowMultiQueries", "true")
                    .withUrlParam("serverTimezone", "Asia/Shanghai");

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        String schema = System.getenv("HOTEL_TEST_SCHEMA");
        if (schema == null) {
            MYSQL.start();
            REDIS.start();
            registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
            registry.add("spring.datasource.username", MYSQL::getUsername);
            registry.add("spring.datasource.password", MYSQL::getPassword);
            registry.add("spring.data.redis.host", REDIS::getHost);
            registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
            initSchema(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        } else {
            if (!schema.matches("hotel_test_[a-f0-9]{32}")) {
                throw new IllegalArgumentException("仅允许使用临时测试库");
            }
            String url = "jdbc:mysql://localhost:3306/" + schema
                    + "?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai";
            String password = System.getenv("DB_PASSWORD");
            initSchema(url + "&allowMultiQueries=true", "root", password);
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> "root");
            registry.add("spring.datasource.password", () -> password);
            registry.add("spring.data.redis.database", () -> 15);
            registry.add("spring.data.redis.host", () -> "localhost");
            registry.add("spring.data.redis.port", () -> 6379);
        }
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "20");
        registry.add("app.jobs.enabled", () -> false);
        registry.add("app.demo.enabled", () -> true);
        registry.add("app.auth.demo-code", () -> "123456");
        registry.add("jwt.secret", () -> "intellihotel-test-secret-key-must-be-long-enough-48b");
        registry.add("hotel.security.aes-key", () -> "MDEyMzQ1Njc4OWFiY2RlZg==");
        registry.add("hotel.security.aes-iv", () -> "MDEyMzQ1Njc4OWFiY2RlZg==");

        registry.add("file.storage.type", () -> "local");
        registry.add("file.storage.local-path", () -> "target/test-uploads");

        // 测试里不打印 SQL，失败时只看断言
        registry.add("mybatis-plus.configuration.log-impl",
                () -> "org.apache.ibatis.logging.nologging.NoLoggingImpl");
        registry.add("logging.level.com.hotel.system", () -> "warn");
    }

    @Autowired
    private RoomOrderService roomOrderService;

    @Autowired
    private RoomInventoryService inventoryService;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private StayService stays;
    @Autowired
    private RoomCapacityService capacity;

    @Test
    void repairThatWouldOversellRollsBack() {
        LocalDate today = LocalDate.now(StayDates.ZONE);
        Long first = book(today, 1);
        for (int i = 1; i < CAPACITY; i++) book(today, 1);
        var room = new com.hotel.system.entity.Room();
        room.setId(jdbc.queryForObject("SELECT MIN(id) FROM room WHERE room_type_id=?", Long.class, roomTypeId));
        room.setStatus(4);
        assertThatThrownBy(() -> capacity.save(room, false)).isInstanceOf(BusinessException.class);
        assertThat(inventoryService.countSellableRooms(roomTypeId)).isEqualTo(CAPACITY);
        roomOrderService.cancelOrder(first);
        capacity.save(room, false);
        assertThat(inventoryService.availability(roomTypeId, today, today.plusDays(1)).getMinAvailable()).isZero();
    }

    private Long userId;
    private Long roomTypeId;

    @BeforeEach
    void setUp() {
        userId = ensureUser();
        roomTypeId = createRoomTypeWithRooms(CAPACITY);
    }

    // ==================== 用例 ====================

    @Test
    @DisplayName("200 线程抢 10 间房：只有 10 单成功，每天 booked 恰好等于容量")
    void concurrentBookingNeverOversells() throws Exception {
        LocalDate checkIn = LocalDate.now(StayDates.ZONE).plusDays(30);
        LocalDate checkOut = checkIn.plusDays(3);

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            futures.add(pool.submit(() -> {
                startGate.await();
                try {
                    roomOrderService.createOrder(userId, order(checkIn, checkOut));
                    return true;
                } catch (BusinessException e) {
                    return false;   // 满房被正确拒绝
                }
            }));
        }
        startGate.countDown();

        int success = 0;
        for (Future<Boolean> future : futures) {
            if (future.get(120, TimeUnit.SECONDS)) {
                success++;
            }
        }
        pool.shutdown();

        assertThat(success)
                .as("成功订单数必须等于房型容量，多一单就是超卖")
                .isEqualTo(CAPACITY);

        List<LocalDate> nights = checkIn.datesUntil(checkOut).toList();
        assertThat(nights).hasSize(3);
        for (LocalDate night : nights) {
            assertThat(bookedOf(night))
                    .as("%s 的 booked 应为 %d", night, CAPACITY)
                    .isEqualTo(CAPACITY);
        }

        assertThat(countOrders())
                .as("数据库里的待支付订单数应与成功数一致，不能有幽灵订单")
                .isEqualTo(CAPACITY);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM order_room_hold WHERE room_type_id = ?",
                Integer.class, roomTypeId))
                .as("每个成功订单占 3 天，应有 30 条占用明细")
                .isEqualTo(CAPACITY * 3);
    }

    @Test
    @DisplayName("某天满房不影响其他日期：这正是旧版「一个计数器 + 锁死房间」做不到的")
    void fullDateDoesNotBlockOtherDates() {
        LocalDate busyDay = LocalDate.now(StayDates.ZONE).plusDays(40);
        LocalDate otherDay = busyDay.plusDays(1);

        for (int i = 0; i < CAPACITY; i++) {
            roomOrderService.createOrder(userId, order(busyDay, busyDay.plusDays(1)));
        }
        assertThat(bookedOf(busyDay)).isEqualTo(CAPACITY);

        // 同日再订：必须被拒绝
        assertThatThrownBy(() -> roomOrderService.createOrder(userId, order(busyDay, busyDay.plusDays(1))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已满房");

        // 隔壁日期：必须照常可订
        String orderNo = roomOrderService.createOrder(userId, order(otherDay, otherDay.plusDays(1)));
        assertThat(orderNo).isNotBlank();
        assertThat(bookedOf(otherDay)).isEqualTo(1);
        assertThat(bookedOf(busyDay)).as("订隔壁日期不能影响满房那天").isEqualTo(CAPACITY);
    }

    @Test
    @DisplayName("取消订单按天精确归还：取消一单后可重新订同一日期")
    void cancelReleasesExactly() {
        LocalDate checkIn = LocalDate.now(StayDates.ZONE).plusDays(50);
        LocalDate checkOut = checkIn.plusDays(2);

        List<Long> orderIds = new ArrayList<>();
        for (int i = 0; i < CAPACITY; i++) {
            String orderNo = roomOrderService.createOrder(userId, order(checkIn, checkOut));
            orderIds.add(jdbc.queryForObject(
                    "SELECT id FROM room_order WHERE order_no = ?", Long.class, orderNo));
        }
        assertThat(bookedOf(checkIn)).isEqualTo(CAPACITY);
        assertThat(bookedOf(checkIn.plusDays(1))).isEqualTo(CAPACITY);

        roomOrderService.cancelOrder(orderIds.get(0));

        assertThat(bookedOf(checkIn)).isEqualTo(CAPACITY - 1);
        assertThat(bookedOf(checkIn.plusDays(1))).isEqualTo(CAPACITY - 1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM order_room_hold WHERE room_type_id = ?",
                Integer.class, roomTypeId))
                .as("取消后占用明细应被删除，避免重复归还")
                .isEqualTo((CAPACITY - 1) * 2);

        // 库存归还后应能重新订回满房
        roomOrderService.createOrder(userId, order(checkIn, checkOut));
        assertThat(bookedOf(checkIn)).isEqualTo(CAPACITY);
        assertThat(bookedOf(checkIn.plusDays(1))).isEqualTo(CAPACITY);
    }

    @Test
    @DisplayName("重复取消不会重复归还库存")
    void doubleCancelIsIdempotent() {
        LocalDate checkIn = LocalDate.now(StayDates.ZONE).plusDays(60);
        String orderNo = roomOrderService.createOrder(userId, order(checkIn, checkIn.plusDays(1)));
        Long orderId = jdbc.queryForObject(
                "SELECT id FROM room_order WHERE order_no = ?", Long.class, orderNo);

        roomOrderService.cancelOrder(orderId);
        assertThat(bookedOf(checkIn)).isZero();

        assertThatThrownBy(() -> roomOrderService.cancelOrder(orderId))
                .isInstanceOf(BusinessException.class);
        assertThat(bookedOf(checkIn))
                .as("第二次取消不能再减 booked")
                .isZero();
    }

    @Test
    @DisplayName("前台余房视图与下单判定同源：空表查询不写入，余量随订单变化")
    void availabilityReflectsRealInventory() {
        LocalDate checkIn = LocalDate.now(StayDates.ZONE).plusDays(80);
        LocalDate checkOut = checkIn.plusDays(3);

        // 首次查询：表里还没有库存行，应按物理房间数计算
        RoomAvailabilityVO before = inventoryService.availability(roomTypeId, checkIn, checkOut);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM room_type_inventory WHERE room_type_id=?",
                Integer.class, roomTypeId)).isZero();
        assertThat(before.getMinAvailable()).isEqualTo(CAPACITY);
        assertThat(before.getDays()).hasSize(3);
        assertThat(before.getDays()).allSatisfy(d -> {
            assertThat(d.getAvailable()).isEqualTo(CAPACITY);
            assertThat(d.getBooked()).isZero();
        });

        // 订 3 单 3 晚：每天占用 3 间
        for (int i = 0; i < 3; i++) {
            roomOrderService.createOrder(userId, order(checkIn, checkOut));
        }
        RoomAvailabilityVO after = inventoryService.availability(roomTypeId, checkIn, checkOut);
        assertThat(after.getMinAvailable()).isEqualTo(CAPACITY - 3);
        assertThat(after.getDays()).allSatisfy(
                d -> assertThat(d.getAvailable()).isEqualTo(CAPACITY - 3));

        // 只把首日订到满：首日应标满房，次日仍有 7 间
        for (int i = 0; i < CAPACITY - 3; i++) {
            roomOrderService.createOrder(userId, order(checkIn, checkIn.plusDays(1)));
        }
        RoomAvailabilityVO partial = inventoryService.availability(roomTypeId, checkIn, checkOut);
        assertThat(partial.getMinAvailable()).as("任一天满房，整段就不可订").isZero();
        assertThat(partial.getDays().get(0).getAvailable()).isZero();
        assertThat(partial.getDays().get(1).getAvailable()).isEqualTo(CAPACITY - 3);
        assertThat(partial.getDays().get(2).getAvailable()).isEqualTo(CAPACITY - 3);

        // 列表页用的批量接口必须与单查口径一致
        assertThat(inventoryService.minRemainBatch(List.of(roomTypeId), checkIn, checkOut))
                .containsEntry(roomTypeId, partial.getMinAvailable());
    }

    @Test
    void aFullSecondNightRollsBackTheFirst() {
        LocalDate start = LocalDate.now(StayDates.ZONE);
        for (int i = 0; i < CAPACITY; i++) {
            roomOrderService.createOrder(userId, order(start.plusDays(1), start.plusDays(2)));
        }
        assertThatThrownBy(() -> roomOrderService.createOrder(userId, order(start, start.plusDays(2))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("已满房");
        assertThat(inventoryService.availability(roomTypeId, start, start.plusDays(1))
                .getMinAvailable()).isEqualTo(CAPACITY);
        assertThat(countOrders()).isEqualTo(CAPACITY);
    }

    private Long book(LocalDate start, int nights) {
        String number = roomOrderService.createOrder(userId, order(start, start.plusDays(nights)));
        return jdbc.queryForObject("SELECT id FROM room_order WHERE order_no=?", Long.class, number);
    }

    @Autowired
    private com.hotel.system.service.FoodOrderService dining;

    @Test
    void mealsRequireAnOwnedActiveStayAndCannotRestockTwice() {
        Long id = book(LocalDate.now(StayDates.ZONE), 1);
        roomOrderService.payOrder(id, userId);
        jdbc.update("INSERT INTO food_product(name, price, stock) VALUES('测试早餐', 25, 4)");
        Long product = jdbc.queryForObject("SELECT id FROM food_product WHERE name='测试早餐'", Long.class);
        var item = new com.hotel.system.dto.FoodOrderItemDTO();
        item.setProductId(product);
        item.setCount(2);
        var request = new com.hotel.system.dto.FoodOrderCreateDTO();
        request.setRoomOrderId(id);
        request.setItems(new java.util.ArrayList<>(List.of(item)));
        try {
            com.hotel.system.util.UserContext.setUserId(userId);
            assertThatThrownBy(() -> dining.createOrder(request)).isInstanceOf(BusinessException.class);
            stays.checkIn(id, List.of(new Guest("餐饮测试", "13900000001", "110000200001010001")));
            com.hotel.system.util.UserContext.setUserId(userId + 1);
            assertThatThrownBy(() -> dining.createOrder(request)).isInstanceOf(BusinessException.class);
            com.hotel.system.util.UserContext.setUserId(userId);
            dining.createOrder(request);
            Long meal = jdbc.queryForObject("SELECT id FROM food_order WHERE room_order_id=?", Long.class, id);
            String stock = "SELECT stock FROM food_product WHERE id=?";
            assertThat(jdbc.queryForObject(stock, Integer.class, product)).isEqualTo(2);
            com.hotel.system.util.UserContext.setUserId(userId + 1);
            assertThatThrownBy(() -> dining.payOrder(meal)).isInstanceOf(BusinessException.class);
            assertThatThrownBy(() -> dining.cancelOrder(meal)).isInstanceOf(BusinessException.class);
            com.hotel.system.util.UserContext.setUserId(userId);
            dining.cancelOrder(meal);
            assertThatThrownBy(() -> dining.cancelOrder(meal)).isInstanceOf(BusinessException.class);
            assertThat(jdbc.queryForObject(stock, Integer.class, product)).isEqualTo(4);
        } finally {
            com.hotel.system.util.UserContext.clear();
        }
    }

    @Test
    void refundRestoresNightsAndPointsOnlyOnce() {
        LocalDate start = LocalDate.now(StayDates.ZONE).plusDays(4);
        Long id = book(start, 2);
        String balance = "SELECT COALESCE(SUM(points),0) FROM user_member WHERE user_id=?";
        int before = jdbc.queryForObject(balance, Integer.class, userId);
        roomOrderService.payOrder(id, userId);
        assertThatThrownBy(() -> roomOrderService.refundOrder(id, userId + 1)).isInstanceOf(BusinessException.class);
        assertThat(bookedOf(start)).isEqualTo(1);
        roomOrderService.refundOrder(id, userId);
        assertThat(roomOrderService.getById(id).getOrderStatus()).isEqualTo(7);
        assertThat(bookedOf(start)).isZero();
        assertThat(bookedOf(start.plusDays(1))).isZero();
        assertThatThrownBy(() -> roomOrderService.refundOrder(id, userId)).isInstanceOf(BusinessException.class);
        assertThat(jdbc.queryForObject(balance, Integer.class, userId)).isEqualTo(before);
    }

    @Autowired
    private com.hotel.system.service.CleanTaskService cleaning;

    @Test
    void dispatchRequiresOwnerAndReassignmentKeepsRoomBlocked() {
        Long id = book(LocalDate.now(StayDates.ZONE), 1);
        roomOrderService.payOrder(id, userId);
        stays.checkIn(id, List.of(new Guest("保洁测试", "13900000001", "110000200001010001")));
        stays.finish(id);
        Long room = roomOrderService.getById(id).getRoomId();
        Long task = jdbc.queryForObject("SELECT id FROM clean_task WHERE room_id=?", Long.class, room);
        var duplicate = new com.hotel.system.dto.CleanTaskCreateDTO();
        duplicate.setRoomId(room);
        assertThatThrownBy(() -> cleaning.createTask(duplicate)).isInstanceOf(BusinessException.class);
        var dispatch = new com.hotel.system.dto.CleanTaskAssignDTO();
        dispatch.setTaskId(task);
        dispatch.setCleanerId(userId);
        assertThatThrownBy(() -> cleaning.assignTask(dispatch)).isInstanceOf(BusinessException.class);
        for (String phone : List.of("13900007771", "13900007772")) {
            jdbc.update("INSERT INTO user(phone,username,status) VALUES(?,'保洁',1)", phone);
            jdbc.update("INSERT INTO user_role(user_id,role_id) SELECT id,3 FROM user WHERE phone=?", phone);
        }
        Long first = jdbc.queryForObject("SELECT id FROM user WHERE phone='13900007771'", Long.class);
        Long second = jdbc.queryForObject("SELECT id FROM user WHERE phone='13900007772'", Long.class);
        dispatch.setCleanerId(first);
        cleaning.assignTask(dispatch);
        try {
            com.hotel.system.util.UserContext.setUserId(second);
            assertThatThrownBy(() -> cleaning.acceptTask(task)).isInstanceOf(BusinessException.class);
            com.hotel.system.util.UserContext.setUserId(first);
            cleaning.acceptTask(task);
            var error = new com.hotel.system.dto.CleanTaskErrorDTO();
            error.setTaskId(task);
            error.setErrorDesc("需补充布草");
            cleaning.reportError(error);
            dispatch.setCleanerId(second);
            cleaning.reassignTask(dispatch);
            assertThatThrownBy(() -> cleaning.acceptTask(task)).isInstanceOf(BusinessException.class);
            assertThat(jdbc.queryForObject("SELECT status FROM room WHERE id=?", Integer.class, room)).isEqualTo(3);
            com.hotel.system.util.UserContext.setUserId(second);
            cleaning.acceptTask(task);
            cleaning.finishTask(task);
            assertThatThrownBy(() -> cleaning.finishTask(task)).isInstanceOf(BusinessException.class);
            assertThat(jdbc.queryForObject("SELECT status FROM room WHERE id=?", Integer.class, room)).isEqualTo(1);
        } finally {
            com.hotel.system.util.UserContext.clear();
        }
    }

    @Test
    void paymentAndCheckInHaveSeparateEffects() {
        Long id = book(LocalDate.now(StayDates.ZONE), 2);
        assertThatThrownBy(() -> roomOrderService.payOrder(id, userId + 1))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不存在");
        roomOrderService.payOrder(id, userId);
        assertThat(roomOrderService.getById(id).getRoomId()).isNull();
        assertThatThrownBy(() -> roomOrderService.payOrder(id, userId)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> roomOrderService.cancelOrder(id)).isInstanceOf(BusinessException.class);
        List<Guest> guests = List.of(new Guest("测试甲", "13900000001", "110000200001010001"),
                new Guest("测试乙", "13900000002", "110000200001010002"));
        stays.checkIn(id, guests);
        var order = roomOrderService.getById(id);
        assertThat(order.getOrderStatus()).isEqualTo(4);
        assertThat(order.getRoomId()).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM hotel_customer WHERE room_id=? "
                + "AND status=1 AND customer_id_card NOT IN (?,?)", Integer.class,
                order.getRoomId(), guests.get(0).idCard(), guests.get(1).idCard())).isEqualTo(2);
        assertThatThrownBy(() -> stays.checkIn(id, guests)).isInstanceOf(BusinessException.class);
        stays.finish(id);
        assertThat(roomOrderService.getById(id).getOrderStatus()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM hotel_customer WHERE room_id=? AND status=2",
                Integer.class, order.getRoomId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM room WHERE id=?", Integer.class,
                order.getRoomId())).isEqualTo(3);
        assertThatThrownBy(() -> stays.finish(id)).isInstanceOf(BusinessException.class);
    }

    @Test
    void timeoutOfDamagedOrderRollsBackWithoutBlockingNextOrder() {
        LocalDate date = LocalDate.now(StayDates.ZONE).plusDays(10);
        Long broken = book(date, 2);
        Long healthy = book(date.plusDays(2), 1);
        jdbc.update("UPDATE room_order SET create_time=DATE_SUB(NOW(),INTERVAL 31 MINUTE) WHERE id IN (?,?)",
                broken, healthy);
        jdbc.update("UPDATE room_type_inventory SET booked=0 WHERE room_type_id=? AND biz_date=?",
                roomTypeId, date.plusDays(1));
        assertThatThrownBy(() -> roomOrderService.payOrder(healthy, userId)).isInstanceOf(BusinessException.class);
        roomOrderService.processTimeoutOrders();
        assertThat(roomOrderService.getById(broken).getOrderStatus()).isEqualTo(1);
        assertThat(bookedOf(date)).isEqualTo(1);
        assertThat(roomOrderService.getById(healthy).getOrderStatus()).isEqualTo(6);
        assertThat(bookedOf(date.plusDays(2))).isZero();
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private com.fasterxml.jackson.databind.ObjectMapper json;

    @Test
    void publicCatalogAndSessionLifecycle() throws Exception {
        mvc.perform(get("/user/roomType/list")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/user/roomType/list").param("checkIn", "2099-01-01"))
                .andExpect(jsonPath("$.code").value(400));
        mvc.perform(get("/user/order/page")).andExpect(jsonPath("$.code").value(401));
        mvc.perform(post("/api/file/upload")).andExpect(jsonPath("$.code").value(401));
        var response = mvc.perform(post("/api/user/login").param("phone", "13900000001")
                        .param("code", "123456")).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.user.password").doesNotExist())
                .andReturn().getResponse();
        var data = json.readTree(response.getContentAsByteArray()).get("data");
        String access = data.get("accessToken").asText();
        String refresh = data.get("refreshToken").asText();
        for (String path : List.of("/cleaner/task/my", "/admin/operations/overview", "/admin/operations/dispatch")) {
            mvc.perform(get(path).header("Authorization", "Bearer " + access)).andExpect(jsonPath("$.code").value(403));
        }
        mvc.perform(get("/admin/roomOrder/page").header("Authorization", "Bearer " + access))
                .andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/user/order/page").header("Authorization", "Bearer " + refresh))
                .andExpect(jsonPath("$.code").value(40101));
        mvc.perform(post("/api/token/refresh").param("refreshToken", access))
                .andExpect(jsonPath("$.code").value(40101));
        var rotated = mvc.perform(post("/api/token/refresh").param("refreshToken", refresh))
                .andExpect(jsonPath("$.code").value(200)).andReturn().getResponse();
        String next = json.readTree(rotated.getContentAsByteArray()).path("data").path("refreshToken").asText();
        mvc.perform(post("/api/token/refresh").param("refreshToken", refresh))
                .andExpect(jsonPath("$.code").value(401));
        mvc.perform(post("/api/logout").header("Authorization", "Bearer " + access))
                .andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/user/order/page").header("Authorization", "Bearer " + access))
                .andExpect(jsonPath("$.code").value(401));
        mvc.perform(post("/api/token/refresh").param("refreshToken", next))
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void deletedRoomsAreExcludedAndPagingIsBounded() {
        jdbc.update("UPDATE room SET is_deleted=1 WHERE room_type_id=? LIMIT 1", roomTypeId);
        assertThat(inventoryService.countSellableRooms(roomTypeId)).isEqualTo(CAPACITY - 1);
        LocalDate day = LocalDate.now(StayDates.ZONE);
        Long last = book(day, 1);
        var page = roomOrderService.pageUserOrders(userId, 1, 1, null);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(page.getRecords().get(0).getId()).isEqualTo(last);
        assertThat(page.getRecords().get(0).getHotelName()).isNotBlank();
        assertThat(page.getTotal()).isEqualTo(jdbc.queryForObject(
                "SELECT COUNT(*) FROM room_order WHERE user_id=?", Long.class, userId));
        assertThatThrownBy(() -> roomOrderService.pageUserOrders(userId, 1, -1, null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void concurrentArrivalsReceiveDifferentRooms() throws Exception {
        LocalDate date = LocalDate.now(StayDates.ZONE);
        Long first = book(date, 1);
        Long second = book(date, 1);
        roomOrderService.payOrder(first, userId);
        roomOrderService.payOrder(second, userId);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            List<Future<Long>> arrivals = new ArrayList<>();
            for (Long id : List.of(first, second)) {
                arrivals.add(pool.submit(() -> {
                    start.await();
                    stays.checkIn(id, List.of(new Guest("住客", "13900000002",
                            id.equals(first) ? "110000200001010003" : "110000200001010004")));
                    return roomOrderService.getById(id).getRoomId();
                }));
            }
            start.countDown();
            assertThat(arrivals.get(0).get(15, TimeUnit.SECONDS)).isNotNull()
                    .isNotEqualTo(arrivals.get(1).get(15, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    // ==================== 辅助 ====================

    private OrderCreateDTO order(LocalDate checkIn, LocalDate checkOut) {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setRoomTypeId(roomTypeId);
        dto.setCheckIn(checkIn);
        dto.setCheckOut(checkOut);
        dto.setRentType("日租");
        return dto;
    }

    private int bookedOf(LocalDate bizDate) {
        Integer booked = jdbc.queryForObject(
                "SELECT booked FROM room_type_inventory WHERE room_type_id = ? AND biz_date = ?",
                Integer.class, roomTypeId, bizDate);
        return booked == null ? 0 : booked;
    }

    private int countOrders() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM room_order WHERE room_type_id = ? AND order_status = 1",
                Integer.class, roomTypeId);
        return count == null ? 0 : count;
    }

    private Long ensureUser() {
        String phone = "13900000001";
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user WHERE phone = ?", Integer.class, phone);
        if (exists == null || exists == 0) {
            jdbc.update("INSERT INTO user (phone, password, password_set, username, status) " +
                    "VALUES (?, 'x', 1, 'tester', 1)", phone);
        }
        return jdbc.queryForObject("SELECT id FROM user WHERE phone = ?", Long.class, phone);
    }

    private Long createRoomTypeWithRooms(int capacity) {
        int seq = SEQ.incrementAndGet();
        String typeName = "并发测试房型-" + seq;
        jdbc.update("INSERT INTO room_type (hotel_id, type_name, price, area, bed_num, rent_type, intro, status) " +
                "VALUES (1, ?, 100.00, 30, 2, '日租', '压测用', 1)", typeName);
        Long typeId = jdbc.queryForObject(
                "SELECT id FROM room_type WHERE type_name = ?", Long.class, typeName);
        for (int i = 1; i <= capacity; i++) {
            jdbc.update("INSERT INTO room (hotel_id, room_type_id, room_num, floor, status) " +
                    "VALUES (1, ?, ?, ?, 1)", typeId, "T" + seq + "-" + i, 1);
        }
        return typeId;
    }

    // ==================== schema 初始化 ====================

    private static void initSchema(String url, String username, String password) {
        Path schema = locateSchema();
        try (Connection conn = DriverManager.getConnection(url, username, password);
             Statement st = conn.createStatement()) {
            st.execute(Files.readString(schema, StandardCharsets.UTF_8));
            while (st.getMoreResults() || st.getUpdateCount() != -1) {
                // Consume all statements, including errors from later seed inserts.
            }
        } catch (Exception e) {
            throw new IllegalStateException("初始化测试库失败，schema=" + schema, e);
        }
    }

    private static Path locateSchema() {
        for (Path dir = Paths.get("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve("docs").resolve("hotel_db.sql");
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("找不到 docs/hotel_db.sql");
    }
}
