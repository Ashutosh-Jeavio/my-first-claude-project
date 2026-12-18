package com.example.students.web;

/** The org response envelope: {@code { "data": ..., "meta": { "requestId": ... } }}. */
public record ApiResponse<T>(T data, Meta meta) {

  public record Meta(String requestId) {}

  public static <T> ApiResponse<T> of(T data) {
    return new ApiResponse<>(data, new Meta(RequestIdFilter.currentRequestId()));
  }
}
