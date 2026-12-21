package com.lab.reservation.common;

import java.util.List;

public record PageResponse<T>(long total, List<T> items) {
}
