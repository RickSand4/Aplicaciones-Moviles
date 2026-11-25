package com.upiiz.dm_eohs_exame_iii.model;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

public class ProductResponse {

    @SerializedName("products")
    private List<Product> products = new ArrayList<>();

    public ProductResponse() {
    }

    public ProductResponse(List<Product> products) {
        this.products = products != null ? products : new ArrayList<>();
    }

    public List<Product> getProducts() {
        return products;
    }

    public void setProducts(List<Product> products) {
        this.products = products;
    }
}
