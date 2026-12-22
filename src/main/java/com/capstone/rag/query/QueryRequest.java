package com.capstone.rag.query;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QueryRequest(@NotBlank @Size(max = 4000) String question) {

  // The question is left out so a logged request never carries it.
  @Override
  public String toString() {
    return "QueryRequest[]";
  }
}
