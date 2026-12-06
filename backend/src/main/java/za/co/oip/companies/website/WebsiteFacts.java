package za.co.oip.companies.website;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import za.co.oip.common.reference.Province;
import za.co.oip.companies.website.WebsiteSuggestions.Source;
import za.co.oip.companies.website.WebsiteSuggestions.Suggestion;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads company facts directly from website pages, without AI: schema.org structured data, contact links, labelled
 * values ("VAT 4123456789", "Office" followed by an address) and patterns that are distinctive in South Africa (CIPC
 * registration numbers, CSD supplier numbers, CIDB gradings, B-BBEE levels, ISO certifications). Every value keeps
 * the text it came from. When pages disagree, the first page read (the home page) wins.
 */
final class WebsiteFacts {

    /** A page that was read. The document is modified (line breaks become ", "), so pass a copy you can spare. */
    record Page(URI url, Document doc) {
    }

    private static final int EVIDENCE_CONTEXT = 70;

    static final Pattern REGISTRATION = Pattern.compile("(?<![\\d/])((?:CK\\s?)?(?:19|20)\\d{2}/\\d{6}/\\d{2})(?![\\d/])");
    static final Pattern VAT = Pattern.compile("(?i)\\bVAT(?![a-z])[^0-9]{0,30}?(4\\d{9})(?!\\d)"); // "VAT4123…" when label and value are adjacent elements
    static final Pattern CSD = Pattern.compile("\\b(MAAA\\d{7})(?!\\d)");
    static final Pattern CIDB_MENTION = Pattern.compile("\\b(?i:CIDB)\\b");
    static final Pattern CIDB_GRADE = Pattern.compile("\\b([1-9])\\s?(CE|GB|ME|EB|EP|SO|SQ|SH|SL|SM|SI|SB|SF|SG|SK|SN|SW|SA|SC|SD|SE|SJ)\\b");
    private static final String LEVEL = "([1-8]|one|two|three|four|five|six|seven|eight)";
    static final Pattern BBBEE_BEFORE = Pattern.compile("(?i)\\b(?:B-?BBEE|BEE)\\b[^.\\d]{0,40}?\\blevel\\s*" + LEVEL + "\\b");
    static final Pattern BBBEE_AFTER = Pattern.compile("(?i)\\blevel\\s*" + LEVEL + "\\s*(?:\\(\\s*\\d{1,3}\\s*%\\s*\\)\\s*)?(?:B-?BBEE|BBBEE|BEE)\\b");
    static final Pattern ISO = Pattern.compile("\\bISO\\s?/?\\s?(9001|14001|45001|27001|22000|50001|17025|13485|3834|20000|22301|37001|18001)\\b");
    static final Pattern LEGAL_NAME = Pattern.compile(
            "((?:[A-Z0-9][\\w&'.\\-]*\\s){1,7}?)\\((?:Pty|PTY|pty)\\)\\s?(?:Ltd|LTD|Limited|ltd)\\b\\.?|"
                    + "((?:[A-Z0-9][\\w&'.\\-]*\\s){1,7}?)Proprietary Limited\\b");
    static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    static final Pattern PHONE = Pattern.compile("(?<![\\d+])((?:\\+27\\s?(?:\\(0\\)\\s?)?|0)\\d{2}[\\s-]?\\d{3}[\\s-]?\\d{4})(?!\\d)");
    static final Pattern POSTAL = Pattern.compile("(?i)\\b((?:P\\.?\\s?O\\.?\\s?Box|Postnet Suite|Private Bag)\\s?[A-Z]?\\d+[^|•·]{0,100}?\\b\\d{4})\\b");
    private static final Pattern CITY_BEFORE_CODE = Pattern.compile("([A-Z][A-Za-z' -]{2,40}?)\\s*,?\\s*(\\d{4})\\b");
    private static final Pattern ADDRESS_LABEL = Pattern.compile(
            "(?i)^(?:physical |street |office |head office |postal |our |business )?(?:address|office|head office|location|find us|visit us)\\s*:?$");
    private static final Pattern IMAGE_NAME = Pattern.compile("(?i)\\.(png|jpe?g|gif|svg|webp)$");
    private static final List<String> PREFERRED_MAILBOXES = List.of("info", "tenders", "tender", "sales", "enquiries", "enquiry", "admin", "contact", "office");
    private static final Set<String> LEADING_NOISE = Set.of("©", "(c)", "copyright", "all", "rights", "reserved", "-", "–", "—", "|", "by", "welcome", "to");

    /** Sites with several service areas list 40 or more; the profile takes 200. */
    private static final int MAX_SERVICES = 60;
    private static final Pattern SERVICES_HEADING = Pattern.compile(
            "(?i)\\b(services|what we do|what we offer|our expertise|capabilities|solutions|specialis(e|ing) in|areas of expertise)\\b");
    /** Sections whose cards are not services: steps, values, people, clients, products, contact details, figures. */
    private static final Pattern NOT_SERVICES = Pattern.compile(
            "(?i)\\b(approach|process(es)?|how-?we-?work|methodolog(y|ies)|values|team|people|leadership|testimonials?|clients?|"
                    + "partners?|contact|news|blog|faq|pricing|products?|tech|stack|stats|figures|careers|vacanc(y|ies)|why|"
                    + "benefits?|features?|awards?|gallery|footer)\\b"); // whole words: "Information Technology" is not "tech"

    private final JsonMapper json;
    private final Map<String, Suggestion> single = new LinkedHashMap<>();
    private final Map<String, Suggestion> listed = new LinkedHashMap<>();

    private WebsiteFacts(JsonMapper json) {
        this.json = json;
    }

    /** Suggestions read directly from the pages, home page first. */
    static List<Suggestion> extract(List<Page> pages, JsonMapper json) {
        WebsiteFacts f = new WebsiteFacts(json);
        for (Page p : pages) {
            p.doc().select("br").forEach(br -> br.replaceWith(new TextNode(", ")));
        }
        // Most reliable first: a field keeps the first value found.
        for (Page p : pages) f.structuredData(p);
        for (Page p : pages) f.links(p);
        for (Page p : pages) f.labelledValues(p);
        for (Page p : pages) f.patterns(p);
        for (Page p : pages) f.meta(p);
        for (Page p : pages) f.services(p);
        f.deriveLocation();
        List<Suggestion> out = new ArrayList<>(f.single.values());
        out.addAll(f.listed.values());
        return out;
    }

    // --- schema.org JSON-LD ---

    private void structuredData(Page p) {
        for (Element script : p.doc().select("script[type=application/ld+json]")) {
            JsonNode root;
            try {
                root = json.readTree(script.data());
            } catch (RuntimeException e) {
                continue; // malformed structured data is common; skip it
            }
            List<JsonNode> nodes = new ArrayList<>();
            collect(root, nodes);
            for (JsonNode n : nodes) {
                if (!isOrganisation(n)) continue;
                String where = "Structured data (schema.org) on the page";
                put("legalName", text(n, "legalName"), where, p);
                put("tradingName", text(n, "name"), where, p);
                put("description", abbreviate(text(n, "description"), 2000), where, p);
                String email = text(n, "email");
                if (email != null) put("contactEmail", email.replaceFirst("(?i)^mailto:", "").trim(), where, p);
                put("contactPhone", text(n, "telephone"), where, p);
                String vat = text(n, "vatID");
                if (vat != null && vat.replaceAll("\\s", "").matches("4\\d{9}")) put("vatNumber", vat.replaceAll("\\s", ""), where, p);
                JsonNode a = n.get("address");
                if (a != null && a.isObject()) {
                    List<String> parts = new ArrayList<>();
                    for (String k : List.of("streetAddress", "addressLocality", "addressRegion", "postalCode")) {
                        String v = text(a, k);
                        if (v != null) parts.add(v);
                    }
                    if (!parts.isEmpty()) put("physicalAddress", String.join(", ", parts), where, p);
                    put("city", text(a, "addressLocality"), where, p);
                    Province.parse(text(a, "addressRegion")).ifPresent(pr -> put("province", pr.name(), where, p));
                } else if (a != null && a.isString()) {
                    put("physicalAddress", a.asString().trim(), where, p);
                }
            }
        }
    }

    private static void collect(JsonNode n, List<JsonNode> out) {
        if (n == null) return;
        if (n.isArray()) {
            for (JsonNode c : n) collect(c, out);
        } else if (n.isObject()) {
            out.add(n);
            collect(n.get("@graph"), out);
        }
    }

    private static boolean isOrganisation(JsonNode n) {
        JsonNode t = n.get("@type");
        List<String> types = new ArrayList<>();
        if (t != null && t.isArray()) t.forEach(x -> types.add(x.asString()));
        else if (t != null) types.add(t.asString());
        return types.stream().anyMatch(s -> s.matches("(?i).*(Organization|Organisation|Corporation|Business|Company|Contractor|Service|Store).*"));
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        if (v == null || !v.isValueNode()) return null;
        String s = v.asString().trim();
        return s.isEmpty() ? null : s;
    }

    // --- mailto: and tel: links ---

    private void links(Page p) {
        String siteHost = baseHost(p.url());
        String best = null;
        int bestRank = Integer.MAX_VALUE;
        Element bestLink = null;
        for (Element a : p.doc().select("a[href^=mailto:]")) {
            String address = a.attr("href").substring("mailto:".length()).split("\\?")[0].trim();
            if (!EMAIL.matcher(address).matches() || IMAGE_NAME.matcher(address).find()) continue;
            int rank = mailboxRank(address, siteHost);
            if (rank < bestRank) {
                best = address;
                bestRank = rank;
                bestLink = a;
            }
        }
        if (best != null) put("contactEmail", best, "E-mail link: " + bestLink.text(), p);
        for (Element a : p.doc().select("a[href^=tel:]")) {
            String number = a.attr("href").substring("tel:".length()).trim();
            if (number.replaceAll("\\D", "").length() >= 9) {
                put("contactPhone", a.text().isBlank() ? number : a.text().trim(), "Phone link: " + number, p);
                break;
            }
        }
    }

    private static int mailboxRank(String address, String siteHost) {
        String[] parts = address.toLowerCase(Locale.ROOT).split("@");
        int rank = parts[1].endsWith(siteHost) ? 0 : 100;
        int idx = PREFERRED_MAILBOXES.indexOf(parts[0]);
        return rank + (idx < 0 ? 50 : idx);
    }

    // --- "Label" next to its value ---

    private void labelledValues(Page p) {
        for (Element e : p.doc().getAllElements()) {
            String label = e.ownText().trim();
            if (label.isEmpty() || label.length() > 40 || e.childrenSize() > 0) continue;
            Element valueEl = e.nextElementSibling();
            if (valueEl == null) continue;
            String value = valueEl.text().trim();
            if (value.isEmpty() || value.length() > 300) continue;
            String evidence = label + " " + value;
            if (ADDRESS_LABEL.matcher(label).matches() && value.matches(".*\\d.*")) {
                put(label.toLowerCase(Locale.ROOT).startsWith("postal") ? "postalAddress" : "physicalAddress", value, evidence, p);
            }
        }
    }

    // --- distinctive patterns in the page text ---

    private void patterns(Page p) {
        String text = spacedText(p.doc());
        first(REGISTRATION, text).ifPresent(m -> put("registrationNumber", m.group(1).replaceAll("\\s", " "), around(text, m), p));
        first(VAT, text).ifPresent(m -> put("vatNumber", m.group(1), around(text, m), p));
        first(CSD, text).ifPresent(m -> put("csdSupplierNumber", m.group(1), around(text, m), p));
        cidb(text, p);
        Optional<Matcher> bbbee = first(BBBEE_BEFORE, text).or(() -> first(BBBEE_AFTER, text));
        bbbee.ifPresent(m -> put("bbbeeLevel", "LEVEL_" + levelNumber(m.group(1)), around(text, m), p));
        Matcher iso = ISO.matcher(text);
        while (iso.find()) {
            String name = "ISO " + iso.group(1);
            listed.putIfAbsent("certifications:" + name, new Suggestion("certifications", name, around(text, iso), p.url().toString(), Source.WEBSITE));
        }
        legalName(text, p);
        Matcher postal = POSTAL.matcher(text);
        if (postal.find()) put("postalAddress", postal.group(1).trim(), around(text, postal), p);
        if (!single.containsKey("contactEmail")) {
            Matcher em = EMAIL.matcher(text);
            while (em.find()) {
                if (!IMAGE_NAME.matcher(em.group()).find()) {
                    put("contactEmail", em.group(), around(text, em), p);
                    break;
                }
            }
        }
        first(PHONE, text).ifPresent(m -> put("contactPhone", m.group(1), around(text, m), p));
    }

    /** All gradings in the stretch after a mention of the CIDB, e.g. "CIDB Grading 5GB · 5ME · 5CE". */
    private void cidb(String text, Page p) {
        Matcher mention = CIDB_MENTION.matcher(text);
        while (mention.find()) {
            int end = Math.min(text.length(), mention.end() + 80);
            Matcher g = CIDB_GRADE.matcher(text.substring(mention.end(), end));
            Set<String> grades = new LinkedHashSet<>();
            int last = mention.end();
            while (g.find()) {
                grades.add(g.group(1) + g.group(2));
                last = mention.end() + g.end();
            }
            if (!grades.isEmpty()) {
                StringBuilder value = new StringBuilder();
                for (String grade : grades) {
                    if (value.length() + grade.length() + 2 > 20) break; // the profile field holds 20 characters
                    if (!value.isEmpty()) value.append(", ");
                    value.append(grade);
                }
                put("cidbGrading", value.toString(), snippet(text, mention.start(), last), p);
                return;
            }
        }
    }

    private void legalName(String text, Page p) {
        Matcher m = LEGAL_NAME.matcher(text);
        while (m.find()) {
            String words = m.group(1) != null ? m.group(1) : m.group(2);
            String suffix = m.group(1) != null ? "(Pty) Ltd" : "Proprietary Limited";
            List<String> tokens = new ArrayList<>(List.of(words.trim().split("\\s+")));
            // Start after the end of a previous sentence ("Welcome. Acme (Pty) Ltd"), keeping initials such as "J.R.".
            for (int i = tokens.size() - 1; i >= 0; i--) {
                if (tokens.get(i).matches("[A-Za-z]{3,}[.:!?]")) {
                    tokens.subList(0, i + 1).clear();
                    break;
                }
            }
            while (!tokens.isEmpty() && (LEADING_NOISE.contains(tokens.getFirst().toLowerCase(Locale.ROOT))
                    || tokens.getFirst().matches("\\d{4}[.,]?"))) {
                tokens.removeFirst();
            }
            if (!tokens.isEmpty()) {
                put("legalName", String.join(" ", tokens) + " " + suffix, around(text, m), p);
                return;
            }
        }
    }

    // --- services: card grids and lists in the services parts of a page ---

    /**
     * Services the site lists: the headings of a group of at least three alike cards (same tag and class, one short
     * heading each), or the items of a short list under a heading such as "Our services". Groups inside sections about
     * the process, team, clients, products, contact details and the like are skipped.
     */
    private void services(Page p) {
        if (p.doc().body() == null) return;
        for (Element group : p.doc().body().getAllElements()) {
            if (countServices() >= MAX_SERVICES) return;
            List<Element> cards = group.children();
            if (cards.size() < 3 || !alike(cards)) continue;
            List<String> names = new ArrayList<>();
            for (Element card : cards) {
                var headings = card.select("h2, h3, h4, h5");
                String name = headings.size() == 1 ? headings.first().text().trim() : null;
                if (!isServiceName(name)) {
                    names = null;
                    break;
                }
                names.add(name);
            }
            if (names == null || NOT_SERVICES.matcher(context(group)).find()) continue;
            String where = sectionTitle(group);
            for (String n : names) addService(n, "Listed on the page" + (where == null ? "" : " under \"" + where + "\""), p);
        }
        for (Element heading : p.doc().body().select("h1, h2, h3, h4")) {
            if (!SERVICES_HEADING.matcher(heading.text()).find() || NOT_SERVICES.matcher(heading.text()).find()) continue;
            Element list = heading.nextElementSibling();
            if (list == null || !list.is("ul, ol")) continue;
            List<String> items = list.children().stream().map(li -> li.text().trim()).toList();
            if (items.size() < 2 || !items.stream().allMatch(WebsiteFacts::isServiceName)) continue;
            for (String n : items) addService(n, "Listed under \"" + heading.text().trim() + "\"", p);
        }
    }

    private static boolean alike(List<Element> cards) {
        String tag = cards.getFirst().tagName();
        String cls = cards.getFirst().className();
        return cards.stream().allMatch(c -> c.tagName().equals(tag) && c.className().equals(cls));
    }

    /** A short name, not a figure ("10+ years") or a sentence. */
    private static boolean isServiceName(String name) {
        return name != null && name.length() >= 3 && name.length() <= 60 && !Character.isDigit(name.charAt(0))
                && name.chars().anyMatch(Character::isLetter) && !name.endsWith(".") && name.split("\\s+").length <= 7;
    }

    /** Ids, classes and headings of the group and its enclosing elements, to tell what the section is about. */
    private static String context(Element group) {
        StringBuilder sb = new StringBuilder();
        for (Element e = group; e != null && !e.tagName().equals("body"); e = e.parent()) {
            sb.append(' ').append(e.id()).append(' ').append(e.className()).append(' ').append(e.attr("aria-label"));
            Element label = e.selectFirst("> h1, > h2, > .section-label, > .section-heading");
            if (label != null) sb.append(' ').append(label.text());
            if (e.tagName().equals("section")) break;
        }
        return sb.toString();
    }

    private static String sectionTitle(Element group) {
        for (Element e = group.parent(); e != null && !e.tagName().equals("body"); e = e.parent()) {
            Element label = e.selectFirst(".section-label, h2, h1");
            if (label != null && !label.text().isBlank() && label.text().length() <= 80) return label.text().trim();
            if (e.tagName().equals("section")) break;
        }
        return null;
    }

    private void addService(String name, String evidence, Page p) {
        if (countServices() >= MAX_SERVICES) return;
        listed.putIfAbsent("services:" + name.toLowerCase(Locale.ROOT),
                new Suggestion("services", name, abbreviate(evidence, 300), p.url().toString(), Source.WEBSITE));
    }

    private long countServices() {
        return listed.values().stream().filter(s -> s.field().equals("services")).count();
    }

    // --- page metadata (least specific) ---

    private void meta(Page p) {
        Document d = p.doc();
        String site = d.select("meta[property=og:site_name]").attr("content").trim();
        if (!site.isEmpty()) {
            put("tradingName", site, "Site name in the page metadata", p);
        } else if (!d.title().isBlank()) {
            String name = d.title().split("\\s+[|—–:-]\\s+|\\s+[|—–]")[0].trim();
            if (!name.isEmpty() && name.length() <= 80) put("tradingName", name, "Page title: " + d.title().trim(), p);
        }
        String description = d.select("meta[name=description]").attr("content").trim();
        if (description.isEmpty()) description = d.select("meta[property=og:description]").attr("content").trim();
        if (description.length() >= 40) put("description", abbreviate(description, 2000), "Page description in the metadata", p);
    }

    /** City and province from the address, where structured data did not give them. */
    private void deriveLocation() {
        Suggestion address = single.get("physicalAddress");
        if (address == null) return;
        Page origin = new Page(URI.create(address.sourceUrl()), null);
        if (!single.containsKey("province")) {
            for (Province pr : Province.values()) {
                if (address.value().toLowerCase(Locale.ROOT).contains(pr.displayName().toLowerCase(Locale.ROOT))) {
                    put("province", pr.name(), address.evidence(), origin);
                    break;
                }
            }
        }
        if (!single.containsKey("city")) {
            Matcher m = CITY_BEFORE_CODE.matcher(address.value());
            String city = null;
            while (m.find()) city = m.group(1).replaceAll("^.*,\\s*", "").trim();
            if (city != null && !city.isEmpty() && Province.parse(city).isEmpty()) put("city", city, address.evidence(), origin);
        }
    }

    // --- helpers ---

    /**
     * The visible text with a space at every element boundary. jsoup's text() joins adjacent inline elements, so
     * {@code <span>VAT</span><span>4123456789</span>} would read "VAT4123456789" and labels would not be recognised.
     */
    static String spacedText(Document doc) {
        if (doc.body() == null) return "";
        StringBuilder sb = new StringBuilder();
        org.jsoup.select.NodeTraversor.traverse((node, depth) -> {
            if (node instanceof TextNode t) sb.append(t.text());
            else sb.append(' ');
        }, doc.body());
        return sb.toString().replaceAll("[\\s\\u00A0]+", " ").trim();
    }

    private void put(String field, String value, String evidence, Page p) {
        if (value == null || value.isBlank()) return;
        single.putIfAbsent(field, new Suggestion(field, value.trim(), abbreviate(evidence, 300), p.url().toString(), Source.WEBSITE));
    }

    private static Optional<Matcher> first(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? Optional.of(m) : Optional.empty();
    }

    private static String around(String text, Matcher m) {
        return snippet(text, m.start(), m.end());
    }

    static String snippet(String text, int start, int end) {
        int from = Math.max(0, start - EVIDENCE_CONTEXT);
        int to = Math.min(text.length(), end + EVIDENCE_CONTEXT);
        if (from > 0) from = Math.max(from, text.indexOf(' ', from) + 1);
        if (to < text.length()) {
            int space = text.lastIndexOf(' ', to);
            if (space > end) to = space;
        }
        return (from > 0 ? "…" : "") + text.substring(from, to).trim() + (to < text.length() ? "…" : "");
    }

    private static int levelNumber(String level) {
        return switch (level.toLowerCase(Locale.ROOT)) {
            case "one" -> 1;
            case "two" -> 2;
            case "three" -> 3;
            case "four" -> 4;
            case "five" -> 5;
            case "six" -> 6;
            case "seven" -> 7;
            case "eight" -> 8;
            default -> Integer.parseInt(level);
        };
    }

    static String baseHost(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    static String abbreviate(String s, int max) {
        if (s == null) return null;
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
