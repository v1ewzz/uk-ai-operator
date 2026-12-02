package ru.ukai.ukai;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.ukai.ukai.dialog.ConfirmationIntent;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Подтверждение заявки: разбор по словам целиком, а не по префиксу. */
class ConfirmationIntentTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "да|YES", "Да!|YES", "да, всё верно|YES", "ок|YES", "верно|YES",
            "нет|NO", "не так|NO", "неверно|NO",
            "данные неверные|OTHER", "около подъезда тоже течёт|OTHER", "давайте исправим адрес|OTHER",
            "да но адрес другой|OTHER", "нет воды в квартире|OTHER"
    })
    void parsesWholeWords(String text, ConfirmationIntent expected) {
        assertEquals(expected, ConfirmationIntent.parse(text));
    }

    @org.junit.jupiter.api.Test
    void emptyAndNullAreOther() {
        assertEquals(ConfirmationIntent.OTHER, ConfirmationIntent.parse(""));
        assertEquals(ConfirmationIntent.OTHER, ConfirmationIntent.parse(null));
    }
}
