import { chromium } from "playwright-core";
import assert from "node:assert/strict";

const BASE_URL = process.env.NODUS_BASE_URL || "http://localhost:8080";
const USER_EMAIL = process.env.NODUS_USER || "arman@nodus.local";
const USER_PASSWORD = process.env.NODUS_PASSWORD || "kmzwa8awa";

async function launchBrowser() {
    for (const channel of ["chrome", "msedge"]) {
        try {
            return await chromium.launch({ channel, headless: true });
        } catch {
            // Try next installed system browser channel
        }
    }
    return await chromium.launch({ headless: true });
}

const results = [];

async function runCase(name, fn) {
    const start = Date.now();
    try {
        await fn();
        const ms = Date.now() - start;
        results.push({ name, ok: true, ms });
        console.log(`PASS  [${ms}ms] ${name}`);
    } catch (err) {
        const ms = Date.now() - start;
        results.push({ name, ok: false, ms, error: err.message });
        console.error(`FAIL  [${ms}ms] ${name}`);
        console.error(`      ${err.message}`);
    }
}

async function main() {
    console.log(`Running Nodus UI Smoke Tests against ${BASE_URL}\n`);
    const browser = await launchBrowser();

    const consoleErrors = [];
    const failedRequests = [];

    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const page = await context.newPage();

    page.on("console", (msg) => {
        if (msg.type() === "error") {
            consoleErrors.push(msg.text());
        }
    });
    page.on("pageerror", (err) => {
        consoleErrors.push(err.message);
    });
    page.on("response", (res) => {
        if (res.status() >= 400 && !res.url().includes("/favicon")) {
            failedRequests.push(`${res.status()} ${res.url()}`);
        }
    });

    try {
        await runCase("1. Halaman Login tampil dengan logo LPS, merek Nodus, dan form login", async () => {
            await page.goto(`${BASE_URL}/`, { waitUntil: "networkidle" });
            assert.ok(page.url().endsWith("/login"), `Expected redirect to /login, got ${page.url()}`);

            await page.waitForSelector(".login-brand-title");
            const brandTitle = (await page.locator(".login-brand-title").textContent()).trim();
            assert.equal(brandTitle, "Login");

            const wordmark = (await page.locator(".site-header .wordmark").textContent()).trim();
            assert.equal(wordmark, "Nodus");

            const logoLoaded = await page.locator(".lps-logo-img").evaluate((img) => img.complete && img.naturalWidth > 0);
            assert.ok(logoLoaded, "Logo LPS gagal dimuat");
        });

        await runCase("2. Login Web UI masuk ke halaman Kelola Buku tanpa horizontal overflow", async () => {
            await page.fill("#login-email", USER_EMAIL);
            await page.fill("#login-password", USER_PASSWORD);
            await Promise.all([
                page.waitForURL("**/ui/books"),
                page.click('button[type="submit"]')
            ]);

            await page.waitForSelector("#sidebar-nav");
            const heading = (await page.locator("h1").textContent()).trim();
            assert.equal(heading, "Kelola Buku");

            const hasOverflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
            assert.equal(hasOverflow, false, "Terdeteksi horizontal overflow pada /ui/books desktop");
        });

        await runCase("3. Halaman Detail Buku merender layout 3 kolom, Markdown code card, & navigasi buku", async () => {
            const firstBook = page.locator("#sidebar-nav .nav-booklink").first();
            assert.ok((await firstBook.count()) > 0, "Daftar buku di sidebar kosong");
            await Promise.all([
                page.waitForURL("**/ui/books/*"),
                firstBook.click()
            ]);

            await page.waitForSelector(".doc-book-header");
            assert.ok(await page.locator("#sidebar-nav").isVisible(), "Sidebar kiri tidak tampil");
            assert.ok(await page.locator("#right-outline").isVisible(), "Sidebar kanan Daftar Isi tidak tampil");

            const hasOverflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
            assert.equal(hasOverflow, false, "Terdeteksi horizontal overflow pada detail buku desktop");

            // Cek interaksi Daftar Isi (klik item pertama)
            const outlineLink = page.locator("#right-outline a[data-outline-link]").first();
            if ((await outlineLink.count()) > 0) {
                await outlineLink.click();
            }

            // Cek Markdown code block card jika ada pada buku pertama
            const codeCards = page.locator(".md-code-card");
            if ((await codeCards.count()) > 0) {
                assert.ok(await codeCards.first().locator(".md-code-header").isVisible(), "Header .md-code-card tidak tampil");
                assert.ok(await codeCards.first().locator("[data-copy-code]").isVisible(), "Tombol salin kode tidak tampil");
            }

            // Cek navigasi Sebelumnya / Selanjutnya antar buku
            const pager = page.locator(".book-pager");
            assert.ok(await pager.isVisible(), "Navigasi Sebelumnya/Selanjutnya antar buku tidak tampil");
        });

        await runCase("4. Pencarian Full-Text melalui kotak header berfungsi", async () => {
            await page.fill("#header-search-input", "PostgreSQL");
            await Promise.all([
                page.waitForURL("**/ui/search*"),
                page.press("#header-search-input", "Enter")
            ]);

            const bodyText = await page.locator("main").innerText();
            assert.ok(bodyText.includes("PostgreSQL"), "Hasil pencarian PostgreSQL tidak muncul");
        });

        await runCase("5. Tampilan Mobile (390x844): tombol hamburger transparan membuka drawer tanpa overflow", async () => {
            await page.setViewportSize({ width: 390, height: 844 });
            await page.goto(`${BASE_URL}/ui/books`, { waitUntil: "networkidle" });

            const drawerToggle = page.locator("#drawer-toggle");
            assert.ok(await drawerToggle.isVisible(), "Tombol hamburger mobile (#drawer-toggle) tidak tampil");

            const bg = await drawerToggle.evaluate((el) => getComputedStyle(el).backgroundColor);
            assert.ok(bg === "rgba(0, 0, 0, 0)" || bg === "transparent", `Tombol hamburger seharusnya transparan, dapat ${bg}`);

            await drawerToggle.click();
            await page.waitForTimeout(200);
            const isOpen = await page.locator("#sidebar-nav").evaluate((el) => el.getAttribute("data-open") === "true" || el.classList.contains("is-open"));
            assert.ok(isOpen, "Drawer sidebar mobile gagal terbuka");

            const hasOverflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
            assert.equal(hasOverflow, false, "Terdeteksi horizontal overflow pada tampilan mobile");
        });

        await runCase("6. Dropdown profil dan tombol Keluar (Logout) mengarahkan kembali ke /login", async () => {
            await page.setViewportSize({ width: 1440, height: 900 });
            await page.goto(`${BASE_URL}/ui/books`, { waitUntil: "networkidle" });

            await page.click("[data-profile-toggle]");
            await page.waitForSelector("#profile-dropdown:not([hidden])");

            await Promise.all([
                page.waitForURL("**/login"),
                page.click('#profile-dropdown button[type="submit"]')
            ]);
            assert.ok(page.url().endsWith("/login"), "Logout tidak mengarahkan ke /login");
        });

        await runCase("7. Tidak ada error JavaScript di console maupun respons HTTP >= 400", async () => {
            assert.deepEqual(consoleErrors, [], `Console/Page errors ditemukan: ${consoleErrors.join(" | ")}`);
            assert.deepEqual(failedRequests, [], `Request gagal ditemukan: ${failedRequests.join(" | ")}`);
        });
    } finally {
        await browser.close();
    }

    const passed = results.filter((r) => r.ok).length;
    const failed = results.length - passed;
    console.log(`\nSummary: ${passed}/${results.length} UI smoke tests passed (${failed} failed).`);
    if (failed > 0) {
        process.exit(1);
    }
}

main().catch((err) => {
    console.error("Fatal error:", err);
    process.exit(1);
});
