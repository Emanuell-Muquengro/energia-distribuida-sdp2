package ao.ucan.energia.node.network;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/allocations — o que este nó recebe/envia na ronda actual. */
@RestController
@RequestMapping("/api/allocations")
public class LedgerController {

    private final AllocationLedger ledger;

    public LedgerController(AllocationLedger ledger) {
        this.ledger = ledger;
    }

    @GetMapping
    public AllocationLedger.LedgerView current() {
        return ledger.view();
    }
}
