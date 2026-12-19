import { createServer } from 'vite'

const servers = []
try {
  for (const mode of ['web', 'admin', 'cleaner']) {
    const server = await createServer({ mode, server: { host: '127.0.0.1' } })
    servers.push(server)
    await server.listen()
    console.log('hotel-' + mode)
    server.printUrls()
  }
} catch (error) {
  await Promise.allSettled(servers.map(server => server.close()))
  throw error
}
