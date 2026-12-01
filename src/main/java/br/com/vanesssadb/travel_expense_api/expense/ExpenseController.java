package br.com.vanesssadb.travel_expense_api.expense;

import br.com.vanesssadb.travel_expense_api.expense.dto.ExpenseRequest;
import br.com.vanesssadb.travel_expense_api.expense.dto.ExpenseResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/trips/{tripId}/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> create(@PathVariable Long tripId,
                                                  @Valid @RequestBody ExpenseRequest request) {
        ExpenseResponse created = expenseService.create(tripId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public List<ExpenseResponse> findAll(@PathVariable Long tripId,
                                         @RequestParam(required = false) ExpenseCategory category) {
        return expenseService.findAll(tripId, category);
    }

    @GetMapping("/{id}")
    public ExpenseResponse findById(@PathVariable Long tripId, @PathVariable Long id) {
        return expenseService.findById(tripId, id);
    }

    @PutMapping("/{id}")
    public ExpenseResponse update(@PathVariable Long tripId, @PathVariable Long id,
                                  @Valid @RequestBody ExpenseRequest request) {
        return expenseService.update(tripId, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long tripId, @PathVariable Long id) {
        expenseService.delete(tripId, id);
        return ResponseEntity.noContent().build();
    }
}
