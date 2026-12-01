import { defineConfig } from '@playwright/test';
import base from './playwright.config';

export default defineConfig({
  ...base,
  testDir: './tests/live',
  outputDir: '../quality-artifacts/playwright-live/results',
  reporter: [['list'], ['html', { open: 'never', outputFolder: '../quality-artifacts/playwright-live/report' }]],
});
