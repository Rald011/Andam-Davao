import { test } from "node:test";
import assert from "node:assert/strict";
import {
  PAGASA_FEED_URL,
  fetchPagasaAlerts,
  fetchPagasaText,
  selectRecentEntries,
} from "../src/pagasa/fetch.mjs";
import {
  PAGASA_CAP_URL,
  PAGASA_NOW,
  capXml,
  fakeFetch,
  feedEntry,
  feedXml,
  okResponse,
  statusResponse,
} from "./pagasa-fakes.mjs";

test("only recent feed entries are fetched and a bad CAP is skipped", async () => {
  const badUrl = "https://src.panahon.gov.ph/cap-tool/output/gfa/cap-2.cap";
  const oldUrl = "https://src.panahon.gov.ph/cap-tool/output/gfa/old.cap";
  const insecureUrl = "http://src.panahon.gov.ph/cap-tool/output/gfa/insecure.cap";
  const feed = feedXml([
    feedEntry({ id: "cap-1" }),
    feedEntry({ id: "cap-2", updated: "2026-12-26T01:30:00+08:00", url: badUrl }),
    feedEntry({ id: "old", updated: "2026-12-18T01:00:00+08:00", url: oldUrl }),
    feedEntry({ id: "insecure", updated: "2026-12-26T01:40:00+08:00", url: insecureUrl }),
  ]);
  const fetchImpl = fakeFetch({
    [PAGASA_FEED_URL]: okResponse(feed),
    [PAGASA_CAP_URL]: okResponse(capXml({ id: "cap-1" })),
    [badUrl]: okResponse("<alert>broken"),
  });
  const logs = [];

  const result = await fetchPagasaAlerts(fetchImpl, {
    now: PAGASA_NOW,
    log: (line) => logs.push(line),
  });

  assert.equal(result.feedEntries, 4);
  assert.equal(result.recentEntries, 3);
  assert.equal(result.alerts.length, 1);
  assert.equal(result.alerts[0].identifier, "cap-1");
  assert.equal(result.capSkipped, 2);
  assert.equal(result.capFailed, 2);
  assert.equal(fetchImpl.calls.some((call) => call.url === oldUrl), false);
  assert.equal(fetchImpl.calls.some((call) => call.url === insecureUrl), false);
  assert.ok(logs.some((line) => line.includes("cap-2.cap")));
  assert.ok(logs.some((line) => line.includes("insecure.cap")));
});

test("PAGASA fetches reject non-HTTPS and non-allowlisted hosts, including after redirects", async () => {
  await assert.rejects(
    () => fetchPagasaText(fakeFetch({}), "http://publicalert.pagasa.dost.gov.ph/feeds/"),
    /must use HTTPS/,
  );
  await assert.rejects(
    () => fetchPagasaText(fakeFetch({}), "https://example.com/feed"),
    /host is not allowed/,
  );

  const evilRedirect = fakeFetch({
    [PAGASA_FEED_URL]: statusResponse(302, { location: "https://evil.example/feed" }),
  });
  await assert.rejects(
    () => fetchPagasaText(evilRedirect, PAGASA_FEED_URL),
    /host is not allowed/,
  );
  assert.equal(evilRedirect.calls.length, 1);

  const downgrade = fakeFetch({
    [PAGASA_FEED_URL]: statusResponse(301, {
      location: "http://src.panahon.gov.ph/feed",
    }),
  });
  await assert.rejects(
    () => fetchPagasaText(downgrade, PAGASA_FEED_URL),
    /must use HTTPS/,
  );
  assert.equal(downgrade.calls.length, 1);

  const allowedUrl = "https://src.panahon.gov.ph/feed.xml";
  const allowedRedirect = fakeFetch({
    [PAGASA_FEED_URL]: statusResponse(302, { location: allowedUrl }),
    [allowedUrl]: okResponse("<feed/>"),
  });
  const text = await fetchPagasaText(allowedRedirect, PAGASA_FEED_URL);

  assert.equal(text, "<feed/>");
  assert.equal(allowedRedirect.calls.length, 2);
  assert.equal(allowedRedirect.calls[0].url, PAGASA_FEED_URL);
  assert.equal(allowedRedirect.calls[1].url, allowedUrl);
  for (const call of allowedRedirect.calls) {
    assert.equal(call.init.redirect, "manual");
  }
});

test("PAGASA fetch timeouts abort requests and a hanging CAP is skipped", async () => {
  let capSignal;
  const hangingCap = (url, init) => {
    if (url === PAGASA_FEED_URL) {
      return Promise.resolve(
        okResponse(feedXml([feedEntry({ id: "cap-1" })])),
      );
    }
    capSignal = init.signal;
    return new Promise(() => {});
  };
  const logs = [];

  const result = await fetchPagasaAlerts(hangingCap, {
    now: PAGASA_NOW,
    timeoutMs: 10,
    log: (line) => logs.push(line),
  });

  assert.equal(result.alerts.length, 0);
  assert.equal(result.capSkipped, 1);
  assert.equal(result.capFailed, 1);
  assert.equal(capSignal.aborted, true);
  assert.ok(logs.some((line) => line.includes("timed out after 10ms")));

  await assert.rejects(
    () => fetchPagasaText(() => new Promise(() => {}), PAGASA_FEED_URL, { timeoutMs: 10 }),
    /timed out after 10ms/,
  );
});

test("PAGASA CAP fetches are concurrency limited", async () => {
  const entries = Array.from({ length: 8 }, (_, index) =>
    feedEntry({
      id: `cap-${index + 1}`,
      updated: `2026-12-26T01:0${index}:00+08:00`,
      url: `https://src.panahon.gov.ph/cap-tool/output/gfa/cap-${index + 1}.cap`,
    }),
  );
  let active = 0;
  let maxActive = 0;
  const fetchImpl = async (url) => {
    if (url === PAGASA_FEED_URL) return okResponse(feedXml(entries));
    active += 1;
    maxActive = Math.max(maxActive, active);
    await new Promise((resolve) => setTimeout(resolve, 20));
    active -= 1;
    const id = url.split("/").at(-1).replace(".cap", "");
    return okResponse(capXml({ id }));
  };

  const result = await fetchPagasaAlerts(fetchImpl, {
    now: PAGASA_NOW,
    concurrency: 4,
    log: () => {},
  });

  assert.equal(result.alerts.length, 8);
  assert.equal(maxActive, 4);
});

test("recent entry selection keeps entries inside the 7 day window and ignores invalid dates", () => {
  const entries = [
    { id: "recent", updated: "2026-12-25T20:00:00Z" },
    { id: "week", updated: "2026-12-20T00:00:00Z" },
    { id: "edge", updated: "2026-12-19T00:00:00Z" },
    { id: "old", updated: "2026-12-18T23:59:59Z" },
    { id: "bad", updated: "not a date" },
  ];

  assert.deepEqual(
    selectRecentEntries(entries, { now: PAGASA_NOW }).map((entry) => entry.id),
    ["recent", "week", "edge"],
  );
});

test("every recent CAP failing with a certificate error is attempted and counted", async () => {
  const urls = [1, 2, 3].map(
    (index) => `https://src.panahon.gov.ph/cap-tool/output/gfa/cert-${index}.cap`,
  );
  const feed = feedXml(
    urls.map((url, index) =>
      feedEntry({
        id: `cert-${index + 1}`,
        updated: `2026-12-26T01:0${index}:00+08:00`,
        url,
      }),
    ),
  );
  const calls = [];
  const fetchWithCertErrors = async (url) => {
    calls.push(url);
    if (url === PAGASA_FEED_URL) return okResponse(feed);
    const error = new TypeError("fetch failed");
    error.cause = Object.assign(new Error("certificate has expired"), {
      code: "CERT_HAS_EXPIRED",
    });
    throw error;
  };
  const logs = [];

  const result = await fetchPagasaAlerts(fetchWithCertErrors, {
    now: PAGASA_NOW,
    log: (line) => logs.push(line),
  });

  assert.equal(result.recentEntries, 3);
  assert.equal(result.alerts.length, 0);
  assert.equal(result.capFailed, 3);
  assert.equal(result.capSkipped, 3);
  assert.deepEqual(
    calls.filter((url) => url !== PAGASA_FEED_URL).sort(),
    [...urls].sort(),
  );
  for (const url of urls) {
    assert.ok(logs.some((line) => line.includes(url)));
  }
  assert.ok(logs.some((line) => line.includes("CERT_HAS_EXPIRED")));
});
