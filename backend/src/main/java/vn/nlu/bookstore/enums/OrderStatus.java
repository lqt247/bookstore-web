package vn.nlu.bookstore.enums;

public enum OrderStatus {
    PENDING, CONFIRMED, SHIPPING, COMPLETED, CANCELLED;

    /** Luồng hợp lệ: PENDING → CONFIRMED → SHIPPING → COMPLETED; được hủy khi PENDING hoặc CONFIRMED. */
    public boolean canMoveTo(OrderStatus next) {
        return switch (this) {
            case PENDING -> next == CONFIRMED || next == CANCELLED;
            case CONFIRMED -> next == SHIPPING || next == CANCELLED;
            case SHIPPING -> next == COMPLETED;
            case COMPLETED, CANCELLED -> false;
        };
    }
}
