package com.capstone.rag.query;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class QueryController {

  private final QueryService service;

  public QueryController(QueryService service) {
    this.service = service;
  }

  @PostMapping(
      path = "/api/query",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ApiResponse<RAGResponse> query(
      @Valid @RequestBody QueryRequest request, @AuthenticationPrincipal CallerIdentity caller) {
    QueryResult result = service.answer(request.question(), caller);
    return ApiResponse.of(result.response(), result.notices());
  }
}
