import { XMLParser, XMLValidator } from "fast-xml-parser";

const parser = new XMLParser({
  ignoreAttributes: false,
  removeNSPrefix: true,
  parseTagValue: false,
});

const asArray = (value) => (Array.isArray(value) ? value : value === undefined ? [] : [value]);
const objects = (value) =>
  asArray(value).filter((item) => item && typeof item === "object" && !Array.isArray(item));
const text = (value) => {
  if (value === null || value === undefined || typeof value === "object") return "";
  return String(value).trim();
};
const attribute = (value, name) =>
  value && typeof value === "object" ? text(value[`@_${name}`]) : "";

function parseXml(xmlString, label) {
  if (typeof xmlString !== "string") {
    throw new Error(`PAGASA ${label} parse error: input is not XML`);
  }
  const xml = xmlString.replace(/^\uFEFF/, "").trim();
  if (!xml) throw new Error(`PAGASA ${label} parse error: input is not XML`);

  const validation = XMLValidator.validate(xml);
  if (validation !== true) {
    throw new Error(
      `PAGASA ${label} parse error: input is not valid XML (${validation.err.msg})`,
    );
  }
  return parser.parse(xml);
}

function parseEntry(entry) {
  const links = objects(entry.link);
  const capLink = links.find(
    (link) => attribute(link, "type").toLowerCase() === "application/cap+xml",
  );
  return {
    id: text(entry.id),
    title: text(entry.title),
    updated: text(entry.updated),
    url: capLink ? attribute(capLink, "href") : "",
  };
}

export function parsePagasaFeed(xmlString) {
  const doc = parseXml(xmlString, "feed");
  const feed = doc && doc.feed;
  if (!feed || typeof feed !== "object" || Array.isArray(feed)) {
    throw new Error("PAGASA feed parse error: missing feed");
  }

  return {
    title: text(feed.title),
    updated: text(feed.updated),
    entries: objects(feed.entry).map(parseEntry),
  };
}

function parseArea(area) {
  return {
    desc: text(area.areaDesc),
    polygons: asArray(area.polygon).map(text).filter(Boolean),
    geocodes: objects(area.geocode).map((geocode) => ({
      name: text(geocode.valueName),
      value: text(geocode.value),
    })),
  };
}

function parseInfo(info) {
  return {
    category: text(info.category),
    event: text(info.event),
    responseType: text(info.responseType),
    urgency: text(info.urgency),
    severity: text(info.severity),
    certainty: text(info.certainty),
    expires: text(info.expires),
    senderName: text(info.senderName),
    headline: text(info.headline),
    description: text(info.description),
    instruction: text(info.instruction),
    web: text(info.web),
    contact: text(info.contact),
    parameters: objects(info.parameter).map((parameter) => ({
      name: text(parameter.valueName),
      value: text(parameter.value),
    })),
    areas: objects(info.area).map(parseArea),
  };
}

export function parsePagasaCap(xmlString) {
  const doc = parseXml(xmlString, "CAP");
  const alert = doc && doc.alert;
  if (!alert || typeof alert !== "object" || Array.isArray(alert)) {
    throw new Error("PAGASA CAP parse error: missing alert");
  }

  const identifier = text(alert.identifier);
  if (!identifier) {
    throw new Error("PAGASA CAP parse error: missing identifier");
  }
  const msgType = text(alert.msgType);
  if (!msgType) {
    throw new Error("PAGASA CAP parse error: missing msgType");
  }

  return {
    identifier,
    sender: text(alert.sender),
    sent: text(alert.sent),
    status: text(alert.status),
    msgType,
    scope: text(alert.scope),
    references: text(alert.references),
    infos: objects(alert.info).map(parseInfo),
  };
}
