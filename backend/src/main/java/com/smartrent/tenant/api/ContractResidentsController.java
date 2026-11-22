package com.smartrent.tenant.api;
import com.smartrent.identity.application.Actor;
import com.smartrent.tenant.application.ContractResidents;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
@RestController
@Profile("!foundation-test")
@RequestMapping("/api/contracts/{contract}/residents")
public class ContractResidentsController {
 private final ContractResidents residents;
 public ContractResidentsController(ContractResidents residents){this.residents=residents;}
 public record Add(String fullName,String phoneNumber,LocalDate moveIn) {}
 public record Leave(LocalDate moveOut) {}
 @GetMapping Object list(@PathVariable UUID contract){return residents.list(Actor.current(),contract);}
 @PostMapping @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
 Object add(@PathVariable UUID contract,@RequestBody Add body){return residents.add(Actor.current(),contract,body.fullName(),body.phoneNumber(),body.moveIn());}
 @PatchMapping("/{resident}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
 void leave(@PathVariable UUID contract,@PathVariable UUID resident,@RequestBody Leave body){residents.moveOut(Actor.current(),contract,resident,body.moveOut());}
}
