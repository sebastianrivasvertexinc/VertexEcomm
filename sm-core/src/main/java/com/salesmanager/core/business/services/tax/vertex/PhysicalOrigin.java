package com.salesmanager.core.business.services.tax.vertex;

public class PhysicalOrigin{
    public String city;
    public String country;
    public String mainDivision;
    public String postalCode;
    public String streetAddress1;
    public String taxAreaId;

    public PhysicalOrigin() {
    }

    public PhysicalOrigin(Destination location) {
        city = location.city;
        country = location.country;
        mainDivision = location.mainDivision;
        postalCode = location.postalCode;
        streetAddress1 = location.streetAddress1;
        taxAreaId = location.taxAreaId;
    }
}
