export const PAGASA_NOW = new Date("2026-12-26T00:00:00Z");
export const PAGASA_CAP_URL = "https://src.panahon.gov.ph/cap-tool/output/gfa/cap-1.cap";

export function capXml({
  id = "cap-1",
  status = "Actual",
  msgType = "Alert",
  sent = "2026-12-26T01:00:00+08:00",
  expires = "2026-12-27T00:00:00+08:00",
  headline = "SYNTHETIC warning",
  description = "SYNTHETIC description.",
  instruction = "SYNTHETIC instruction.",
} = {}) {
  return `<?xml version="1.0"?>
<alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
  <identifier>${id}</identifier>
  <sender>PAGASA-DOST</sender>
  <sent>${sent}</sent>
  <status>${status}</status>
  <msgType>${msgType}</msgType>
  <scope>Public</scope>
  <info>
    <category>Met</category>
    <event>SYNTHETIC flood advisory</event>
    <responseType>Prepare</responseType>
    <urgency>Future</urgency>
    <severity>Severe</severity>
    <certainty>Likely</certainty>
    <expires>${expires}</expires>
    <senderName>PAGASA-DOST</senderName>
    <headline>${headline}</headline>
    <description>${description}</description>
    <instruction>${instruction}</instruction>
    <area>
      <areaDesc>Davao City</areaDesc>
      <geocode><valueName>PSGC</valueName><value>1130700000</value></geocode>
    </area>
  </info>
</alert>`;
}

export function feedEntry({
  id = "cap-1",
  updated = "2026-12-26T01:00:00+08:00",
  url = PAGASA_CAP_URL,
} = {}) {
  return { id, updated, url };
}

export function feedXml(entries) {
  const items = entries
    .map(
      (entry) => `<entry>
  <id>urn:uuid:${entry.id}</id>
  <title>SYNTHETIC ${entry.id}</title>
  <updated>${entry.updated}</updated>
  <link type="application/cap+xml" href="${entry.url}"/>
</entry>`,
    )
    .join("\n");
  return `<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns="http://www.w3.org/2005/Atom">
<title>PAGASA CAP FEED</title>
<updated>${entries[0]?.updated ?? "2026-12-26T01:00:00+08:00"}</updated>
${items}
</feed>`;
}

export function okResponse(text) {
  return {
    ok: true,
    status: 200,
    headers: { get: () => null },
    text: async () => text,
  };
}

export function statusResponse(status, headers = {}) {
  return {
    ok: false,
    status,
    headers: {
      get: (name) => headers[String(name).toLowerCase()] ?? null,
    },
    text: async () => "",
  };
}

export function fakeFetch(routes) {
  const calls = [];
  const fetchImpl = async (url, init) => {
    calls.push({ url, init });
    const route = routes[url];
    if (route === undefined) throw new Error(`unexpected fetch: ${url}`);
    return typeof route === "function" ? route(url, init) : route;
  };
  fetchImpl.calls = calls;
  return fetchImpl;
}
