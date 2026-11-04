package com.hkust.marketplace;

import java.util.LinkedHashMap;

/** A database projection with explicit conversion helpers. */
public final class Row extends LinkedHashMap<String, Object> {
  public String text(String key) {
    Object value = get(key);
    return value == null ? "" : value.toString();
  }

  public long number(String key) {
    Object value = get(key);
    return value == null || value.toString().isBlank() ? 0 : Long.parseLong(value.toString());
  }

  public boolean is(String key, String value) {
    return text(key).equals(value);
  }
}
