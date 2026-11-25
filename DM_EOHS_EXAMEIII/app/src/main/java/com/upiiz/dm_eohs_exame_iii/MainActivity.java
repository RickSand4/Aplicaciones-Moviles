package com.upiiz.dm_eohs_exame_iii;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.upiiz.dm_eohs_exame_iii.model.Product;
import com.upiiz.dm_eohs_exame_iii.model.ProductResponse;
import com.upiiz.dm_eohs_exame_iii.network.ApiService;
import com.upiiz.dm_eohs_exame_iii.network.RetrofitClient;
import com.upiiz.dm_eohs_exame_iii.ui.ProductAdapter;

import java.io.IOException;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private RecyclerView rvProducts;
    private ProgressBar progressBar;
    private TextView tvError;
    private TextView tvEmpty;
    private MaterialButton btnConsultar;
    private MaterialButton btnActualizar;
    private ProductAdapter adapter;
    private ApiService api;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        api = RetrofitClient.getApiService();
        applyWindowInsets();
        bindViews();
        setupRecyclerView();
        setupActions();

        showEmpty(R.string.empty_initial);
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void bindViews() {
        rvProducts = findViewById(R.id.rvProducts);
        progressBar = findViewById(R.id.progressBar);
        tvError = findViewById(R.id.tvError);
        tvEmpty = findViewById(R.id.tvEmpty);
        btnConsultar = findViewById(R.id.btnConsultar);
        btnActualizar = findViewById(R.id.btnActualizar);
    }

    private void setupRecyclerView() {
        adapter = new ProductAdapter(this::openDetail);
        rvProducts.setLayoutManager(new LinearLayoutManager(this));
        rvProducts.setAdapter(adapter);
        rvProducts.setHasFixedSize(true);
    }

    private void setupActions() {
        btnConsultar.setOnClickListener(view -> loadProducts());
        btnActualizar.setOnClickListener(view -> loadProducts());
    }

    private void loadProducts() {
        setLoading(true);
        api.getProducts().enqueue(new Callback<ProductResponse>() {
            @Override
            public void onResponse(@NonNull Call<ProductResponse> call,
                                   @NonNull Response<ProductResponse> response) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                if (response.isSuccessful()) {
                    ProductResponse body = response.body();
                    List<Product> products = body != null ? body.getProducts() : null;
                    adapter.setProducts(products);
                    if (products == null || products.isEmpty()) {
                        showEmpty(R.string.empty_products);
                    } else {
                        tvEmpty.setVisibility(View.GONE);
                    }
                    tvError.setVisibility(View.GONE);
                } else {
                    showError(getString(R.string.error_http, response.code()), null);
                }
                setLoading(false);
            }

            @Override
            public void onFailure(@NonNull Call<ProductResponse> call, @NonNull Throwable throwable) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                if (throwable instanceof IOException) {
                    showError(getString(R.string.error_no_connection), throwable);
                } else {
                    showError(getString(R.string.error_generic), throwable);
                }
                setLoading(false);
            }
        });
    }

    private void showError(String message, Throwable throwable) {
        if (throwable != null) {
            Log.e(TAG, message, throwable);
        } else {
            Log.e(TAG, message);
        }
        tvError.setText(message);
        tvError.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void showEmpty(int messageResId) {
        tvEmpty.setText(messageResId);
        tvEmpty.setVisibility(View.VISIBLE);
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnConsultar.setEnabled(!loading);
        btnActualizar.setEnabled(!loading);
        if (loading) {
            tvError.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.GONE);
        }
    }

    private void openDetail(Product product) {
        startActivity(DetailActivity.newIntent(this, product));
    }
}
