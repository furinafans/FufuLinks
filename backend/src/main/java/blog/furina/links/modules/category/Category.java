package blog.furina.links.modules.category;

public record Category(long id, String slug, String name) {
    public static final String SLUG_PATTERN = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*";
}
