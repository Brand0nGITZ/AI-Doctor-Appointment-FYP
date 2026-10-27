import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import type { Plugin } from 'vite'

function canonicalLocalhost(): Plugin {
  return {
    name: 'carelink-canonical-localhost',
    configureServer(server) {
      server.middlewares.use((request, response, next) => {
        const host = request.headers.host || ''
        if (host.startsWith('127.0.0.1:')) {
          response.statusCode = 307
          response.setHeader('Location', `http://localhost:${host.split(':')[1]}${request.url || '/'}`)
          response.end()
          return
        }
        next()
      })
    },
  }
}

export default defineConfig({ plugins: [react(), canonicalLocalhost()], test: { environment: 'jsdom', globals: true } })
