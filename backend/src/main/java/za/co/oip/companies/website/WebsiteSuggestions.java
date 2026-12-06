package za.co.oip.companies.website;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * What could be read from a company's website, offered to the user to review before anything is saved. Nothing here
 * is applied to the profile by the server.
 */
public record WebsiteSuggestions(
        @Schema(description = "The address that was read (after normalising, e.g. https:// added)") String website,
        @Schema(description = "Pages that were read") List<String> pagesRead,
        List<Suggestion> suggestions,
        @Schema(description = "Whether Claude interpreted the pages; such suggestions have source AI") boolean aiUsed,
        @Schema(description = "Things the user should know, e.g. pages that could not be read") List<String> notes) {

    /** Where a suggested value came from. */
    public enum Source {
        /** Read directly from the page (structured data, links, or a recognisable pattern such as a VAT number). */
        WEBSITE,
        /** Interpreted by AI from the page text; its evidence quote was found on the page. */
        AI
    }

    /**
     * One suggested value for a profile field. List fields (industries, services, products, operatingRegions,
     * certifications) can have several suggestions.
     */
    public record Suggestion(
            @Schema(description = "Profile field name, as in CompanyProfileDto (certifications: the certification name)") String field,
            String value,
            @Schema(description = "The text on the page this value was taken from") String evidence,
            String sourceUrl,
            Source source) {
    }

    /** Fields that take a list of values. */
    public static final List<String> LIST_FIELDS = List.of("industries", "services", "products", "operatingRegions", "certifications");
}
