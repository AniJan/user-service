package com.devicemon.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devicemon.common.web.BusinessRuleException;
import org.junit.jupiter.api.Test;

class CurrencyCatalogTest {

    private final CurrencyCatalog catalog = new CurrencyCatalog();

    @Test
    void derivesNameFromIsoCode() {
        assertThat(catalog.nameOf("AMD")).isEqualTo("Armenian Dram");
        assertThat(catalog.nameOf("eur")).isEqualTo("Euro");
    }

    @Test
    void rejectsUnknownCode() {
        assertThatThrownBy(() -> catalog.nameOf("XYZ")).isInstanceOf(BusinessRuleException.class);
    }
}
