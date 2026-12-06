package za.co.oip.companies.website;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import za.co.oip.companies.website.WebsiteFacts.Page;
import za.co.oip.companies.website.WebsiteProfileService.AiExtraction;
import za.co.oip.companies.website.WebsiteProfileService.AiValue;
import za.co.oip.companies.website.WebsiteSuggestions.Source;
import za.co.oip.companies.website.WebsiteSuggestions.Suggestion;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Synthetic pages of a fictitious company (TEST DATA), laid out like real small-business sites. */
class WebsiteFactsTest {

    static final String HOME = """
            <html><head><meta charset="utf-8">
            <title>Kloofnek Works — Engineering. Software.</title>
            <meta name="description" content="TEST DATA Kloofnek Works (Pty) Ltd builds roads and writes software.">
            </head><body>
            <nav><a href="#about">About</a><a href="/contact-us">Contact</a><a href="/brochure.pdf">Brochure</a></nav>
            <section id="about">
              <div class="cred-heading">Company Credentials</div>
              <div class="cred-item"><span class="cred-label">Registration</span><span class="cred-value">2015/123456/07</span></div>
              <div class="cred-item"><span class="cred-label">VAT</span><span class="cred-value">4123456789</span></div>
              <div class="cred-item"><span class="cred-label">CSD</span><span class="cred-value">MAAA0123456</span></div>
              <div class="cred-item"><span class="cred-label">CIDB Grading</span><span class="cred-value">6GB · 5ME · 4CE · 3EP</span></div>
              <div class="bbbee-badge">Level 2 B-BBEE Contributor</div>
              <p>Our quality system is certified to ISO 9001:2015 and ISO 45001.</p>
            </section>
            <section id="contact">
              <div><h4>Phone</h4><p><a href="tel:+27110000000">+27 11 000 0000</a></p></div>
              <div><h4>Email</h4><p><a href="mailto:jane@gmail.com">jane@gmail.com</a> <a href="mailto:info@kloofnek.test">info@kloofnek.test</a></p></div>
              <div><h4>Office</h4><p>12 Test Street<br>Kloofnek, 2001<br>Gauteng, South Africa</p></div>
              <p>Postal: PO Box 1234, Kloofnek, 2001</p>
            </section>
            <footer>© 2024 Kloofnek Works (Pty) Ltd. Reg: 2015/123456/07. All rights reserved.</footer>
            </body></html>""";

    static Page page(String url, String html) {
        return new Page(URI.create(url), Jsoup.parse(html, url));
    }

    static Map<String, String> byField(List<Suggestion> s) {
        return s.stream().filter(x -> !WebsiteSuggestions.LIST_FIELDS.contains(x.field()))
                .collect(Collectors.toMap(Suggestion::field, Suggestion::value));
    }

    @Test
    void readsCredentialsContactsAndAddressFromTheHomePage() {
        List<Suggestion> s = WebsiteFacts.extract(List.of(page("https://kloofnek.test/", HOME)), JsonMapper.builder().build());
        Map<String, String> f = byField(s);

        assertThat(f).containsEntry("legalName", "Kloofnek Works (Pty) Ltd")
                .containsEntry("tradingName", "Kloofnek Works")
                .containsEntry("registrationNumber", "2015/123456/07")
                .containsEntry("vatNumber", "4123456789")
                .containsEntry("csdSupplierNumber", "MAAA0123456")
                .containsEntry("cidbGrading", "6GB, 5ME, 4CE, 3EP")
                .containsEntry("bbbeeLevel", "LEVEL_2")
                .containsEntry("contactPhone", "+27 11 000 0000")
                .containsEntry("physicalAddress", "12 Test Street, Kloofnek, 2001, Gauteng, South Africa")
                .containsEntry("city", "Kloofnek")
                .containsEntry("province", "GAUTENG")
                .containsEntry("postalAddress", "PO Box 1234, Kloofnek, 2001");
        // The company's own mailbox beats a personal address listed first.
        assertThat(f).containsEntry("contactEmail", "info@kloofnek.test");
        assertThat(f.get("description")).startsWith("TEST DATA Kloofnek Works");
        assertThat(s).filteredOn(x -> x.field().equals("certifications")).extracting(Suggestion::value)
                .containsExactly("ISO 9001", "ISO 45001");
        assertThat(s).allSatisfy(x -> {
            assertThat(x.source()).isEqualTo(Source.WEBSITE);
            assertThat(x.evidence()).isNotBlank();
        });
        assertThat(s).filteredOn(x -> x.field().equals("vatNumber")).first()
                .satisfies(x -> assertThat(x.evidence()).contains("VAT 4123456789"));
    }

    @Test
    void readsServicesFromCardGridsAndServiceListsButNotFromOtherSections() {
        String html = """
                <html><body>
                <section id="hero"><div class="stats"><div class="stat"><h3>10+ Years</h3></div><div class="stat"><h3>200+ Projects</h3></div>
                  <div class="stat"><h3>50+ People</h3></div></div></section>
                <section id="it"><div class="section-label">Information Technology</div><h2>Software is our niche.</h2>
                  <div class="card-grid">
                    <div class="card"><h3>Web Applications</h3><p>TEST DATA</p></div>
                    <div class="card"><h3>API Design &amp; Integration</h3><p>TEST DATA</p></div>
                    <div class="card"><h3>Cloud Migration</h3><p>TEST DATA</p></div>
                  </div></section>
                <section id="approach"><h2>Our approach</h2><div class="steps">
                  <div class="step"><h4>Requirements</h4></div><div class="step"><h4>Design</h4></div><div class="step"><h4>Maintenance</h4></div>
                </div></section>
                <section id="team"><div class="people"><div class="p"><h4>Jane Test</h4></div><div class="p"><h4>John Test</h4></div>
                  <div class="p"><h4>Sam Test</h4></div></div></section>
                <div><h2>Our Services</h2><ul><li>Road maintenance</li><li>Cloud migration</li><li>Plant hire</li></ul></div>
                </body></html>""";
        List<Suggestion> s = WebsiteFacts.extract(List.of(page("https://kloofnek.test/", html)), JsonMapper.builder().build());
        assertThat(s).filteredOn(x -> x.field().equals("services")).extracting(Suggestion::value)
                .containsExactly("Web Applications", "API Design & Integration", "Cloud Migration", "Road maintenance", "Plant hire");
        assertThat(s).filteredOn(x -> x.value().equals("Web Applications")).first()
                .satisfies(x -> assertThat(x.evidence()).contains("Information Technology"));
    }

    @Test
    void structuredDataWinsAndAnEmptyPageSuggestsNothing() {
        String ld = """
                <html><head><title>Home</title><script type="application/ld+json">
                {"@context":"https://schema.org","@graph":[{"@type":["Organization","LocalBusiness"],"name":"Umoya Test Supplies",
                 "legalName":"Umoya Test Supplies (Pty) Ltd","telephone":"011 000 1111","email":"mailto:sales@umoya.test",
                 "address":{"@type":"PostalAddress","streetAddress":"1 Sample Road","addressLocality":"Polokwane","addressRegion":"Limpopo","postalCode":"0700"}}]}
                </script><script type="application/ld+json">{ not json </script></head>
                <body><p>Call 021 999 8888.</p></body></html>""";
        Map<String, String> f = byField(WebsiteFacts.extract(List.of(page("https://umoya.test/", ld)), JsonMapper.builder().build()));
        assertThat(f).containsEntry("legalName", "Umoya Test Supplies (Pty) Ltd")
                .containsEntry("tradingName", "Umoya Test Supplies")
                .containsEntry("contactEmail", "sales@umoya.test")
                .containsEntry("contactPhone", "011 000 1111")
                .containsEntry("city", "Polokwane")
                .containsEntry("province", "LIMPOPO")
                .containsEntry("physicalAddress", "1 Sample Road, Polokwane, Limpopo, 0700");

        assertThat(WebsiteFacts.extract(List.of(page("https://empty.test/", "<html><body><p>Welcome</p></body></html>")),
                JsonMapper.builder().build())).isEmpty();
    }

    @Test
    void aiValuesAreKeptOnlyWhenTheirQuoteIsOnThePage() {
        Page home = page("https://kloofnek.test/", HOME);
        String pageText = home.doc().body().text() + " We build and maintain gravel roads for municipalities across Limpopo.";
        List<Suggestion> s = new ArrayList<>(List.of(new Suggestion("tradingName", "Kloofnek Works", "title", "https://kloofnek.test/", Source.WEBSITE)));
        AiExtraction x = new AiExtraction("A TEST DATA company that builds roads and writes software for municipalities in Limpopo.", List.of(
                new AiValue("services", "Road maintenance", "We build and maintain gravel roads"),
                new AiValue("services", "Mine rehabilitation", "rehabilitates old mines"),          // not on the page
                new AiValue("operatingRegions", "Limpopo", "municipalities across Limpopo"),
                new AiValue("operatingRegions", "Atlantis", "municipalities across Limpopo"),     // not a province
                new AiValue("tradingName", "Kloofnek", "Kloofnek Works"),                         // already read from the page
                new AiValue("vatNumber", "4999999999", "VAT 4123456789")));                       // not a field AI may set
        WebsiteProfileService.merge(x, List.of(home), pageText, s);

        assertThat(s).extracting(Suggestion::field, Suggestion::value, Suggestion::source).containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("tradingName", "Kloofnek Works", Source.WEBSITE),
                org.assertj.core.groups.Tuple.tuple("services", "Road maintenance", Source.AI),
                org.assertj.core.groups.Tuple.tuple("operatingRegions", "LIMPOPO", Source.AI),
                org.assertj.core.groups.Tuple.tuple("description", "A TEST DATA company that builds roads and writes software for municipalities in Limpopo.", Source.AI));
    }
}
