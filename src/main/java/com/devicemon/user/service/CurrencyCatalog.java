package com.devicemon.user.service;

import com.devicemon.common.web.BusinessRuleException;
import java.util.Currency;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** ISO 4217 validation; the currency name is derived, so it can never disagree with the code. */
@Component
public class CurrencyCatalog {

    public String nameOf(String currencyCode) {
        try {
            return Currency.getInstance(currencyCode.toUpperCase(Locale.ROOT)).getDisplayName(Locale.ENGLISH);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("currency-unknown", "Unknown ISO 4217 currency code " + currencyCode);
        }
    }
}
