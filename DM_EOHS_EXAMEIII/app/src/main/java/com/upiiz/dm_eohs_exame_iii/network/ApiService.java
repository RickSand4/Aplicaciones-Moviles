package com.upiiz.dm_eohs_exame_iii.network;

import com.upiiz.dm_eohs_exame_iii.model.ProductResponse;

import retrofit2.Call;
import retrofit2.http.GET;

public interface ApiService {

    @GET("products")
    Call<ProductResponse> getProducts();
}
