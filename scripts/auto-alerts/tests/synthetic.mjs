// SYNTHETIC fixtures for offline tests. Every alert below is invented, not GDACS data.
const escape = (value) => String(value).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");

function parameter(name, value) {
  return `<cap:parameter><cap:valueName>${name}</cap:valueName><cap:value>${escape(value)}</cap:value></cap:parameter>`;
}

function feed({ eventType, eventId, alertLevel, countries, iso3, lat, lon, polygon, headline }) {
  return `<?xml version="1.0" encoding="utf-8"?>
<rss version="2.0" xmlns:geo="http://www.w3.org/2003/01/geo/wgs84_pos#" xmlns:cap="urn:oasis:names:tc:emergency:cap:1.2">
<channel>
<title>SYNTHETIC GDACS feed</title>
<item>
<title>${escape(headline)}</title>
<description>SYNTHETIC alert used only for offline tests.</description>
<link>https://www.gdacs.org/contentdata/resources/${eventType}/${eventId}/cap_${eventId}.xml</link>
<pubDate>Wed, 09 Dec 2026 00:00 GMT</pubDate>
<guid isPermaLink="false">${eventType}${eventId}_1</guid>
<geo:Point><geo:lat>${lat}</geo:lat><geo:long>${lon}</geo:long></geo:Point>
<cap:alert>
<cap:identifier>SYNTHETIC_${eventType}_${eventId}</cap:identifier>
<cap:sender>info-gdacs@gdacs.org</cap:sender>
<cap:sent>2026-12-09T00:00:00-00:00</cap:sent>
<cap:status>Actual</cap:status>
<cap:msgType>Alert</cap:msgType>
<cap:scope>Public</cap:scope>
<cap:incidents>${eventId}</cap:incidents>
<cap:info>
<cap:category>Geo</cap:category>
<cap:event>Synthetic event</cap:event>
<cap:urgency>Expected</cap:urgency>
<cap:severity>Severe</cap:severity>
<cap:certainty>Likely</cap:certainty>
<cap:senderName>Global Disaster Alert and Coordination System</cap:senderName>
<cap:headline>${escape(headline)}</cap:headline>
<cap:description>SYNTHETIC alert used only for offline tests.</cap:description>
<cap:web>https://www.gdacs.org/report.aspx?eventtype=${eventType}&amp;eventid=${eventId}</cap:web>
${parameter("eventid", eventId)}
${parameter("currentepisodeid", "1")}
${parameter("version", "1")}
${parameter("eventtype", eventType)}
${parameter("alertlevel", alertLevel)}
${parameter("country", countries)}
${parameter("iso3", iso3)}
${polygon ? `<cap:polygon>${polygon}</cap:polygon>` : ""}
</cap:info>
</cap:alert>
</item>
</channel>
</rss>`;
}

export const synthetic = {
  orangePhilippinesEarthquake: feed({
    eventType: "EQ",
    eventId: "9101",
    alertLevel: "Orange",
    countries: "Philippines",
    iso3: "PHL",
    lat: "14.6",
    lon: "121.0",
    polygon: "",
    headline: "SYNTHETIC Orange earthquake in the Philippines",
  }),
  redPhilippinesCyclone: feed({
    eventType: "TC",
    eventId: "9102",
    alertLevel: "Red",
    countries: "",
    iso3: "",
    lat: "1.4",
    lon: "78.9",
    polygon: "4.5,115.5 21.5,127.5 21.5,115.5 4.5,127.5",
    headline: "SYNTHETIC Red cyclone with a polygon over the Philippines",
  }),
  orangeFloodCountryTextPhilippines: feed({
    eventType: "FL",
    eventId: "9103",
    alertLevel: "Orange",
    countries: "Malaysia, Philippines",
    iso3: "MYS",
    lat: "3.1",
    lon: "101.6",
    polygon: "",
    headline: "SYNTHETIC Orange flood listing the Philippines in country text",
  }),
  redNonPhilippinesEarthquake: feed({
    eventType: "EQ",
    eventId: "9104",
    alertLevel: "Red",
    countries: "Venezuela",
    iso3: "VEN",
    lat: "10.954",
    lon: "-62.3746",
    polygon: "",
    headline: "SYNTHETIC Red earthquake outside the Philippines",
  }),
  greenPhilippinesEarthquake: feed({
    eventType: "EQ",
    eventId: "9105",
    alertLevel: "Green",
    countries: "Philippines",
    iso3: "PHL",
    lat: "14.6",
    lon: "121.0",
    polygon: "",
    headline: "SYNTHETIC Green earthquake in the Philippines",
  }),
  orangePhilippinesDrought: feed({
    eventType: "DR",
    eventId: "9106",
    alertLevel: "Orange",
    countries: "Philippines",
    iso3: "PHL",
    lat: "14.6",
    lon: "121.0",
    polygon: "",
    headline: "SYNTHETIC Orange drought in the Philippines",
  }),
};
