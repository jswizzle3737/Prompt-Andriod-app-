import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { createApp } from "./server.js";

function startTestServer() {
  return new Promise((resolve) => {
    const server = http.createServer(createApp());
    server.listen(0, "127.0.0.1", () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}` });
    });
  });
}

test("serves index.html, static assets, health endpoint, and SPA fallback", async () => {
  const { server, baseUrl } = await startTestServer();
  try {
    const home = await fetch(`${baseUrl}/`);
    assert.equal(home.status, 200);
    const homeHtml = await home.text();
    assert.match(homeHtml, /PromptOptimizer Companion/);

    const js = await fetch(`${baseUrl}/app.js`);
    assert.equal(js.status, 200);
    assert.match(js.headers.get("content-type") || "", /javascript/);

    const css = await fetch(`${baseUrl}/styles.css`);
    assert.equal(css.status, 200);
    assert.match(css.headers.get("content-type") || "", /css/);

    const health = await fetch(`${baseUrl}/health`);
    assert.equal(health.status, 200);
    assert.deepEqual(await health.json(), { status: "ok" });

    const fallback = await fetch(`${baseUrl}/some/nested/route`);
    assert.equal(fallback.status, 200);
    assert.match(await fallback.text(), /PromptOptimizer Companion/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
