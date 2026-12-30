package vn.nlu.bookstore.util;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Quy ước: DB lưu giờ UTC (LocalDateTime), JSON trả ra có đuôi Z (OffsetDateTime) để frontend tự đổi sang giờ Việt Nam. */
public final class Times {
    private Times() {}

    public static LocalDateTime nowUtc() { return LocalDateTime.now(ZoneOffset.UTC); }

    public static OffsetDateTime utc(LocalDateTime t) { return t == null ? null : t.atOffset(ZoneOffset.UTC); }

    public static LocalDateTime toUtc(OffsetDateTime t) {
        return t == null ? null : t.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
