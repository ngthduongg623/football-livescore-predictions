package vn.football.catalog;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import vn.football.security.SessionRepository.Session;
import java.util.Map;
import vn.football.api.ApiResponse;
import vn.football.api.ApiExceptionHandler.Failure;

@RestController
public class SearchController {
    private final SearchRepository search;

    public SearchController(SearchRepository search) { this.search=search; }

    @GetMapping("/api/v1/search")
    ApiResponse<?> read(@RequestParam String q,@RequestParam(defaultValue="1") int page,
                        @RequestParam(defaultValue="20") int size) {
        return search.read(term(q,page,size),page,size);
    }

    @GetMapping("/api/v1/favorites/search")
    ApiResponse<?> prioritized(@AuthenticationPrincipal Session session,@RequestParam String q,
                               @RequestParam(defaultValue="1") int page) {
        var response=search.read(term(q,page,20),page,20,session.accountId());
        var result=response.data();
        return new ApiResponse<>(Map.of("viewId",session.viewId(),"items",result.items(),"page",result.page(),
            "total",result.total(),"missingPlayerSeasons",result.missingPlayerSeasons()),response.meta());
    }

    private String term(String q,int page,int size) {
        String term=q.strip();
        if (term.isEmpty() || term.codePointCount(0,term.length())>100 || page<1 || size<1 || size>50)
            throw new Failure(400);
        return term;
    }
}
