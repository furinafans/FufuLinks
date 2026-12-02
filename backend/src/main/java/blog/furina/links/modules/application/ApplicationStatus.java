package blog.furina.links.modules.application;

public enum ApplicationStatus {
    PENDING, AI_REVIEWING, AI_SUSPECTED, APPROVED, REJECTED;

    public boolean canReview() {
        return this == PENDING || this == AI_REVIEWING || this == AI_SUSPECTED;
    }
}
