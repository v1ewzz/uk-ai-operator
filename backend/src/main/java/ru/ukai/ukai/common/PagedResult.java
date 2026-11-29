package ru.ukai.ukai.common;

import java.util.List;

public record PagedResult<T>(List<T> items, long total, int page, int size) {
}
