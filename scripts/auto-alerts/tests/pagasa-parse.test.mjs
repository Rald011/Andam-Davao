import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { parsePagasaCap, parsePagasaFeed } from "../src/pagasa/parse.mjs";

const feedSample = readFileSync(
  new URL("../fixtures/pagasa-feed-sample-2026-12-26.xml", import.meta.url),
  "utf8",
);
const capSample = readFileSync(
  new URL("../fixtures/pagasa-cap-gfa-sample-2026-12-07.xml", import.meta.url),
  "utf8",
);

test("real Atom sample parses all entries and selects CAP links", () => {
  const feed = parsePagasaFeed(feedSample);

  assert.equal(feed.title, "PAGASA CAP FEED");
  assert.equal(feed.updated, "2026-12-13T17:24:39+08:00");
  assert.equal(feed.entries.length, 94);
  assert.deepEqual(feed.entries[0], {
    id: "urn:uuid:9951107c-b674-4ae1-bfb6-89036333e75d",
    title: "GFA #3 (Final) - Region 13 (Caraga)",
    updated: "2026-12-13T17:24:39+08:00",
    url: "https://src.panahon.gov.ph/cap-tool/output/gfa/9951107c-b674-4ae1-bfb6-89036333e75d.cap",
  });
  for (const entry of feed.entries) {
    assert.match(entry.url, /^https:\/\/src\.panahon\.gov\.ph\/.+\.cap$/);
  }
});

test("real CAP sample parses top-level fields, areas and geocodes", () => {
  const alert = parsePagasaCap(capSample);

  assert.equal(alert.identifier, "bdb78fc1-0994-44b4-b197-05f090b8cd1b");
  assert.equal(alert.sender, "PAGASA-DOST");
  assert.equal(alert.sent, "2026-12-07T04:32:38+08:00");
  assert.equal(alert.status, "Actual");
  assert.equal(alert.msgType, "Update");
  assert.equal(alert.scope, "Public");
  assert.equal(
    alert.references,
    "PAGASA-DOST,a9c80600-93bb-4169-8cd6-03e352d9f31e,2026-12-06T17:46:24+08:00",
  );
  assert.equal(alert.infos.length, 1);

  const [info] = alert.infos;
  assert.equal(info.category, "Met");
  assert.equal(info.event, "General Flood Advisory (Final)");
  assert.equal(info.responseType, "AllClear");
  assert.equal(info.urgency, "Past");
  assert.equal(info.severity, "Minor");
  assert.equal(info.certainty, "Unlikely");
  assert.equal(info.expires, "2026-12-07T16:32:38+08:00");
  assert.equal(info.senderName, "PAGASA-DOST");
  assert.equal(info.headline, "General Flood Advisory (Final)");
  assert.match(info.description, /WATERCOURSES NO LONGER TO BE AFFECTED/);
  assert.match(info.web, /^http:\/\/www\.pagasa\.dost\.gov\.ph\//);
  assert.equal(info.contact, "PAGASA-DOST");
  assert.deepEqual(info.parameters, [
    { name: "layer:Google:Region:0.1", value: "Region 11 (Davao Region)" },
  ]);

  assert.equal(info.areas.length, 4);
  assert.equal(info.areas[0].desc, "Davao De Oro");
  assert.equal(info.areas[0].polygons.length, 1);
  assert.match(info.areas[0].polygons[0], /^\d+\.\d+,\d+\.\d+/);
  assert.deepEqual(info.areas[0].geocodes, [{ name: "SAME", value: "118200000" }]);
  assert.deepEqual(
    info.areas.map((area) => area.desc),
    ["Davao De Oro", "Davao Del Norte", "Davao Del Sur", "Davao Oriental"],
  );
});

test("BOM and surrounding whitespace are accepted", () => {
  const feed = parsePagasaFeed(`\uFEFF  ${feedSample}  `);
  const alert = parsePagasaCap(`\uFEFF  ${capSample}  `);

  assert.equal(feed.entries.length, 94);
  assert.equal(alert.msgType, "Update");
});

test("a valid empty Atom feed parses to zero entries", () => {
  const feed = parsePagasaFeed(
    '<feed xmlns="http://www.w3.org/2005/Atom"><title>Empty</title></feed>',
  );

  assert.deepEqual(feed.entries, []);
});

test("Atom parser selects the CAP link when alternate links are present", () => {
  const feed = parsePagasaFeed(`
    <feed xmlns="http://www.w3.org/2005/Atom">
      <title>Test</title>
      <entry>
        <id>urn:uuid:one</id>
        <title>First</title>
        <updated>2026-12-26T10:00:00+08:00</updated>
        <link rel="alternate" type="text/html" href="https://example.test/alert" />
        <link type="application/cap+xml" href="https://src.panahon.gov.ph/cap/one.cap" />
      </entry>
      <entry>
        <id>urn:uuid:two</id>
        <title>No CAP link</title>
      </entry>
    </feed>
  `);

  assert.equal(feed.entries.length, 2);
  assert.equal(feed.entries[0].url, "https://src.panahon.gov.ph/cap/one.cap");
  assert.equal(feed.entries[1].url, "");
});

test("CAP parser handles multiple infos, areas, polygons and geocodes", () => {
  const alert = parsePagasaCap(`
    <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
      <identifier>multi-1</identifier>
      <sender>PAGASA-DOST</sender>
      <sent>2026-12-26T10:00:00+08:00</sent>
      <status>Actual</status>
      <msgType>Alert</msgType>
      <info>
        <event>First</event>
        <parameter><valueName>a</valueName><value>b</value></parameter>
        <parameter><valueName>c</valueName><value>d</value></parameter>
        <area>
          <areaDesc>Davao City</areaDesc>
          <polygon>1,2 3,4</polygon>
          <polygon>5,6 7,8</polygon>
          <geocode><valueName>SAME</valueName><value>0112402000</value></geocode>
          <geocode><valueName>PSGC</valueName><value>112402000</value></geocode>
        </area>
        <area><areaDesc>Davao del Sur</areaDesc></area>
      </info>
      <info><event>Second</event></info>
    </alert>
  `);

  assert.equal(alert.infos.length, 2);
  assert.equal(alert.infos[0].areas.length, 2);
  assert.deepEqual(alert.infos[0].areas[0], {
    desc: "Davao City",
    polygons: ["1,2 3,4", "5,6 7,8"],
    geocodes: [
      { name: "SAME", value: "0112402000" },
      { name: "PSGC", value: "112402000" },
    ],
  });
  assert.deepEqual(alert.infos[0].areas[1], { desc: "Davao del Sur", polygons: [], geocodes: [] });
  assert.equal(alert.infos[1].event, "Second");
});

test("a Cancel without info is still a valid parsed CAP", () => {
  const alert = parsePagasaCap(`
    <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
      <identifier>cancel-1</identifier>
      <sender>PAGASA-DOST</sender>
      <sent>2026-12-26T10:00:00+08:00</sent>
      <status>Actual</status>
      <msgType>Cancel</msgType>
      <references>PAGASA-DOST,previous-1,2026-12-26T09:00:00+08:00</references>
    </alert>
  `);

  assert.equal(alert.msgType, "Cancel");
  assert.deepEqual(alert.infos, []);
});

test("junk, empty, truncated and non-string input throws a parse error", () => {
  for (const input of ["not xml", "", "   ", null, undefined, 42, feedSample.slice(0, 500)]) {
    assert.throws(() => parsePagasaFeed(input), /PAGASA feed parse error/);
  }
  for (const input of ["not xml", "", "   ", null, undefined, 42, capSample.slice(0, 500)]) {
    assert.throws(() => parsePagasaCap(input), /PAGASA CAP parse error/);
  }
});

test("wrong root elements and missing required CAP fields throw", () => {
  assert.throws(() => parsePagasaFeed("<alert />"), /missing feed/);
  assert.throws(() => parsePagasaCap("<feed />"), /missing alert/);
  assert.throws(
    () => parsePagasaCap("<alert><sender>x</sender><msgType>Alert</msgType></alert>"),
    /missing identifier/,
  );
  assert.throws(
    () => parsePagasaCap("<alert><identifier>x</identifier></alert>"),
    /missing msgType/,
  );
});
