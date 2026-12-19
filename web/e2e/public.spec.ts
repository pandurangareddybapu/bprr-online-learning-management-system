import { expect, test } from "@playwright/test";

test.describe("public storefront", () => {
  test("home page renders hero, navigation and skip link", async ({ page }) => {
    await page.goto("/");
    await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
    await expect(page.getByRole("link", { name: "Skip to content" })).toBeAttached();
    await expect(page.getByRole("button", { name: "Log in" })).toBeVisible();
  });

  test("catalog search shows results or an empty state", async ({ page }) => {
    await page.goto("/courses?q=java");
    await expect(page.getByRole("heading", { level: 1 })).toContainText("java");
    await expect(page.locator("main")).toBeVisible();
  });

  test("certificate verification handles unknown serials", async ({ page }) => {
    await page.goto("/certificates/verify");
    await page.getByLabel("Certificate ID").fill("LMS-AAAA-BBBB-CCCC");
    await page.getByRole("button", { name: "Verify" }).click();
    await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  });

  test("security headers are set", async ({ request }) => {
    const res = await request.get("/");
    expect(res.headers()["content-security-policy"]).toContain("frame-ancestors 'none'");
    expect(res.headers()["x-content-type-options"]).toBe("nosniff");
  });
});
