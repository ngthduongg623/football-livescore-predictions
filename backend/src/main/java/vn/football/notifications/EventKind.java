package vn.football.notifications;

/** Capability of the input, independent of the account's preferences. */
public enum EventKind {
    REMINDER_15("Nhắc trước trận 15 phút"),
    START("Bắt đầu trận"),
    SCORE("Thay đổi tỷ số"),
    RED_CARD("Thẻ đỏ"),
    PENALTY_AWARDED("Phạt đền"),
    POSTPONED("Hoãn trận"),
    CANCELLED("Hủy trận"),
    RESCHEDULED("Thay đổi lịch đấu"),
    FINISHED("Kết thúc trận"),
    CORRECTION("Đính chính");

    public enum Source { DEMO, FREE, REAL }
    public enum Coverage { SAMPLE, ARCHIVE_ONLY, CONDITIONAL, UNVERIFIED }

    private final String label;

    EventKind(String label) { this.label = label; }

    public String label() { return label; }

    public Coverage coverage(Source source) {
        // Highlightly documents VAR Penalty and VAR Penalty Cancelled, but
        // the Real sample has only kicks. Require observed decisions for coverage.
        if (this == PENALTY_AWARDED && source != Source.FREE) return Coverage.UNVERIFIED;
        return switch (source) {
            case FREE -> Coverage.ARCHIVE_ONLY;
            case REAL -> Coverage.CONDITIONAL;
            case DEMO -> switch (this) {
                case START, RED_CARD, RESCHEDULED -> Coverage.UNVERIFIED;
                default -> Coverage.SAMPLE;
            };
        };
    }
}
