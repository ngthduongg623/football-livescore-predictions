package vn.football.catalog;

import org.springframework.web.bind.annotation.*;
import vn.football.api.ApiResponse;
import vn.football.api.ApiExceptionHandler.Failure;

@RestController
public class SearchController {
    private final SearchRepository search;

    public SearchController(SearchRepository search) { this.search=search; }

    @GetMapping("/api/v1/search")
    ApiResponse<?> read(@RequestParam String q,@RequestParam(defaultValue="1") int page,
                        @RequestParam(defaultValue="20") int size) {
        String term=q.strip();
        if (term.isEmpty() || term.codePointCount(0,term.length())>100 || page<1 || size<1 || size>50)
            throw new Failure(400);
        return search.read(term,page,size);
    }
}
