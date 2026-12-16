package com.salesmanager.core.model.catalog.product;

import java.util.Locale;

public enum RentalStatus {
	RENTED, AVAILABLE;

	public static RentalStatus parseFilter(String value) {
		return value == null || value.isBlank() ? null : valueOf(value.strip().toUpperCase(Locale.ROOT));
	}
}
