package ru.ukai.ukai.delivery;

public record DeliveryResult(boolean success, String errorText) {

    public static DeliveryResult ok() {
        return new DeliveryResult(true, null);
    }

    public static DeliveryResult fail(String errorText) {
        return new DeliveryResult(false, errorText);
    }
}
