import { defineConfig } from '@playwright/test'

const baseURL = 'http://localhost:3000'

export default defineConfig({
  testDir: './tests/e2e',
  use: {
    baseURL,
    browserName: 'chromium',
  },
  webServer: process.env.E2E_DOCKER ? undefined : {
    command: 'npm run start',
    url: baseURL,
    timeout: 120_000,
  },
})
