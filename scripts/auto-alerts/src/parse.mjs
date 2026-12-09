import { XMLParser, XMLValidator } from "fast-xml-parser";

const parser = new XMLParser({
  ignoreAttributes: false,
  removeNSPrefix: true,
  parseTagValue: false,
});

const asArray = (value) => (Array.isArray(value) ? value : value === undefined ? [] : [value]);
const first = (value) => asArray(value)[0];
const text = (value) => (value === null || value === undefined ? "" : String(value).trim());

function parsePolygonBox(polygon) {
  const points = [];
  for (const entry of asArray(polygon)) {
    const match = String(entry).matchAll(/(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)/g);
    for (const pair of match) points.push([Number(pair[1]), Number(pair[2])]);
  }
  if (points.length === 0) return null;

  const lats = points.map((point) => point[0]);
  const lons = points.map((point) => point[1]);
  return {
    minLat: Math.min(...lats),
    maxLat: Math.max(...lats),
    minLon: Math.min(...lons),
    maxLon: Math.max(...lons),
  };
}

function parseCoordinate(value) {
  const raw = text(value);
  if (raw === "") return null;
  const number = Number(raw);
  return Number.isFinite(number) ? number : null;
}

function parseItem(item, index) {
  const alert = item && item.alert;
  const identifier = text(alert && alert.identifier);
  if (!identifier) {
    throw new Error(`GDACS parse error: item ${index + 1} is missing cap:identifier`);
  }

  const info = first(alert.info) || {};
  const parameters = new Map();
  for (const parameter of asArray(info.parameter)) {
    const name = text(parameter && parameter.valueName);
    if (!name) continue;
    if (!parameters.has(name)) parameters.set(name, []);
    parameters.get(name).push(text(parameter.value));
  }
  const parameter = (name) => first(parameters.get(name)) || "";

  const countries = parameter("country")
    .split(",")
    .map((country) => country.trim())
    .filter(Boolean);
  const point = item.Point || {};

  return {
    eventType: parameter("eventtype"),
    eventId: parameter("eventid"),
    version: parameter("version"),
    identifier,
    msgType: text(alert.msgType),
    status: text(alert.status),
    alertLevel: parameter("alertlevel"),
    headline: text(info.headline),
    description: text(info.description),
    countries,
    iso3: parameter("iso3"),
    lat: parseCoordinate(point.lat),
    lon: parseCoordinate(point.long),
    polygonBox: parsePolygonBox(info.polygon),
    reportUrl: text(info.web),
    sentAt: text(alert.sent),
  };
}

export function parseGdacs(xmlString) {
  if (typeof xmlString !== "string") {
    throw new Error("GDACS parse error: input is not XML");
  }
  const xml = xmlString.replace(/^\uFEFF/, "").trim();
  if (!xml) throw new Error("GDACS parse error: input is not XML");

  const validation = XMLValidator.validate(xml);
  if (validation !== true) {
    throw new Error(`GDACS parse error: input is not valid XML (${validation.err.msg})`);
  }

  const doc = parser.parse(xml);
  const channel = doc && doc.rss && doc.rss.channel;
  if (!channel || typeof channel !== "object") {
    throw new Error("GDACS parse error: missing rss/channel");
  }

  const items = asArray(channel.item);
  if (items.length === 0) {
    throw new Error("GDACS parse error: feed has no items");
  }

  return items.map(parseItem);
}
