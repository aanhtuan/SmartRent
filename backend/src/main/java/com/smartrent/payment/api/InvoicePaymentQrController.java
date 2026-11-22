package com.smartrent.payment.api;

import com.smartrent.identity.application.Actor;
import com.smartrent.payment.application.InvoicePaymentQrService;
import java.io.IOException;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/invoices/{id}/payment-qr")
public class InvoicePaymentQrController {
  private final InvoicePaymentQrService service;

  public InvoicePaymentQrController(InvoicePaymentQrService service) {
    this.service = service;
  }

  @GetMapping
  Object get(@PathVariable UUID id) {
    return service.view(Actor.current(), id);
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  Object upload(@PathVariable UUID id, @RequestParam("file") MultipartFile file) throws IOException {
    return service.upload(Actor.current(), id, file.getContentType(), file.getBytes());
  }
}
