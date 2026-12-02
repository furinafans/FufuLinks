package blog.furina.links.modules.category;

public record Category(long id, String slug, String name) {
    public static final String SLUG_PATTERN = "[a-z0-9]+(?:-[a-z0-9]+)*";
}
