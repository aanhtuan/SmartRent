package com.smartrent.contract.application;
import com.smartrent.contract.domain.Contract;
/** Owning modules verify settlement without exposing their repositories. */
public interface ContractSettlementGuard { void ensureSettled(Contract contract); }
