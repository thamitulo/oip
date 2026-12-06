package za.co.oip.companies.website;

import org.junit.jupiter.api.Test;
import za.co.oip.support.FixtureServer;
import za.co.oip.support.IntegrationTest;
import za.co.oip.support.TestApi.Session;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reads a synthetic company website (TEST DATA) served locally. Without an API key no AI is used. */
class WebsiteSuggestionsIT extends IntegrationTest {

    @Test
    void readsTheHomeAndContactPagesAndSavesNothing() throws Exception {
        try (FixtureServer site = new FixtureServer()) {
            site.html("/", """
                    <html><head><title>Sizwe Test Cleaning | Home</title></head><body>
                    <a href="/contact">Contact us</a> <a href="/careers">Careers</a>
                    <p>TEST DATA. Sizwe Test Cleaning (Pty) Ltd is a Level 3 B-BBEE contributor. VAT No: 4000000001.</p>
                    </body></html>""");
            site.html("/contact", """
                    <html><body><h3>Head Office</h3><p>5 Example Avenue<br>Durban, 4001<br>KwaZulu-Natal</p>
                    <a href="mailto:hello@example.test">hello@example.test</a></body></html>""");
            Session s = api().registerTenant("Sizwe Test Cleaning");

            var body = api().read(api().post("/api/v1/companies/profile/website-suggestions", s, Map.of("website", site.url("/")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiUsed").value(false))
                    .andExpect(jsonPath("$.pagesRead", hasItem(site.url("/contact"))))
                    .andExpect(jsonPath("$.suggestions[?(@.field == 'legalName')].value", hasItem("Sizwe Test Cleaning (Pty) Ltd")))
                    .andExpect(jsonPath("$.suggestions[?(@.field == 'vatNumber')].value", hasItem("4000000001")))
                    .andExpect(jsonPath("$.suggestions[?(@.field == 'bbbeeLevel')].value", hasItem("LEVEL_3")))
                    .andExpect(jsonPath("$.suggestions[?(@.field == 'contactEmail')].sourceUrl", hasItem(site.url("/contact"))))
                    .andExpect(jsonPath("$.suggestions[?(@.field == 'province')].value", hasItem("KWAZULU_NATAL")))
                    .andExpect(jsonPath("$.suggestions[?(@.field == 'city')].value", hasItem("Durban"))));
            assertThat(body.get("pagesRead").toString()).doesNotContain("careers");
            assertThat(site.hits("/careers")).isZero();

            // Suggestions only: the profile is unchanged until the user saves.
            api().get("/api/v1/companies/profile", s).andExpect(jsonPath("$.vatNumber").doesNotExist());
        }
    }

    @Test
    void honoursRobotsTxtAndRejectsAddressesThatAreNotWebsites() throws Exception {
        try (FixtureServer site = new FixtureServer()) {
            site.route("/robots.txt", 200, "text/plain", "User-agent: *\nDisallow: /\n").html("/", "<html><body>VAT 4000000001</body></html>");
            Session s = api().registerTenant("Robots Test Co");
            api().post("/api/v1/companies/profile/website-suggestions", s, Map.of("website", site.url("/")))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("robots.txt")));
            assertThat(site.hits("/")).isZero();

            api().post("/api/v1/companies/profile/website-suggestions", s, Map.of("website", "not a website"))
                    .andExpect(status().isUnprocessableContent());
        }
    }
}
