package dev.axonia.broker.application.port.out;

import java.util.List;

import dev.axonia.broker.domain.RealmAccount;

/** Every user the deployment's identity realm holds. */
public interface RealmAccounts {

    List<RealmAccount> all();
}
