package br.com.vanesssadb.travel_expense_api.summary;

import br.com.vanesssadb.travel_expense_api.summary.dto.TripSummaryResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trips/{tripId}/summary")
public class SummaryController {

    private final SummaryService summaryService;

    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping
    public TripSummaryResponse getSummary(@PathVariable Long tripId) {
        return summaryService.getSummary(tripId);
    }
}
