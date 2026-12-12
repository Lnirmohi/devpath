import { expect, test } from '@playwright/test'

// The preview server has no backend, so the register call is answered by the test.
test('a visitor signs up using only the keyboard and sees the check-your-email screen', async ({
  page,
}) => {
  await page.route('**/api/auth/register', (route) =>
    route.fulfill({ status: 202, json: { message: 'sent' } }),
  )
  await page.goto('/sign-up')
  await page.getByLabel('Email').focus()
  await page.keyboard.type('new.user@example.com')
  await page.keyboard.press('Tab')
  await page.keyboard.type('correct horse battery')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Check your email' })).toBeFocused()
})

test('a short password is explained before anything is sent', async ({ page }) => {
  let sent = false
  await page.route('**/api/auth/register', (route) => ((sent = true), route.abort()))
  await page.goto('/sign-up')
  await page.getByLabel('Email').fill('new.user@example.com')
  await page.getByLabel('Password', { exact: true }).fill('short')
  await page.getByRole('button', { name: 'Create account' }).click()
  await expect(page.getByText('Use at least 12 characters.')).toBeVisible()
  expect(sent).toBe(false)
})
