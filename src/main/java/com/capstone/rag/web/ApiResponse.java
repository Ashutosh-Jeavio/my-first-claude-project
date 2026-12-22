package com.capstone.rag.web;

import java.util.List;
import org.slf4j.MDC;

/** The org success envelope. */
public record ApiResponse<T>(T data, ResponseMeta meta) {

  public static <T> ApiResponse<T> of(T data, List<String> notices) {
    return new ApiResponse<>(data, new ResponseMeta(MDC.get(RequestIdFilter.MDC_KEY), notices));
  }
}
