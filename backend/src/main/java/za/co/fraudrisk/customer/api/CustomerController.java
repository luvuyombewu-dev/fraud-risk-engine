
package za.co.fraudrisk.customer.api;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.data.web.PageableDefault;

import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import za.co.fraudrisk.customer.application.CustomerService;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> createCustomer(
            @Valid @RequestBody CreateCustomerRequest request
    ) {

        CustomerResponse response =
                customerService.createCustomer(request);

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{customerId}")
                .buildAndExpand(response.customerId())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{customerId}")
    public ResponseEntity<CustomerResponse> getCustomer(
            @PathVariable UUID customerId
    ) {

        return ResponseEntity.ok(
                customerService.getCustomer(customerId)
        );
    }

    @GetMapping
    public ResponseEntity<CustomerPageResponse> listCustomers(
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable
    ) {

        Page<CustomerResponse> customers =
                customerService.listCustomers(pageable);

        return ResponseEntity.ok(
                CustomerPageResponse.from(customers)
        );
    }

    @PatchMapping("/{customerId}/suspend")
    public ResponseEntity<CustomerResponse> suspendCustomer(
            @PathVariable UUID customerId
    ) {

        return ResponseEntity.ok(
                customerService.suspendCustomer(customerId)
        );
    }

    @PatchMapping("/{customerId}/close")
    public ResponseEntity<CustomerResponse> closeCustomer(
            @PathVariable UUID customerId
    ) {

        return ResponseEntity.ok(
                customerService.closeCustomer(customerId)
        );
    }
}
