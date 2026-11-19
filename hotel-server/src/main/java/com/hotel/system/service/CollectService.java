package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.Collect;
import com.hotel.system.vo.CollectTagVO;
import com.hotel.system.vo.CollectVO;

import java.util.List;

public interface CollectService extends IService<Collect> {

    /** 收藏/取消收藏 toggle，返回当前收藏状态 */
    boolean toggleCollect(Long roomTypeId);

    /** 是否已收藏 */
    boolean isCollected(Long roomTypeId);

    /** 我的收藏列表（分页，支持标签筛选） */
    Page<CollectVO> pageMyCollects(int pageNum, int pageSize, String tag);

    /** 修改收藏标签 */
    void updateTag(Long collectId, String tagName);

    /** 批量删除收藏 */
    void batchDelete(List<Long> ids);

    /** 批量修改标签 */
    void batchUpdateTag(List<Long> ids, String tagName);

    /** 创建自定义标签 */
    void createTag(String tagName);

    /** 删除标签（该标签下的收藏归为"默认"） */
    void deleteTag(String tagName);

    /** 我的标签列表（含每个标签下的收藏数） */
    List<CollectTagVO> myTags();
}
