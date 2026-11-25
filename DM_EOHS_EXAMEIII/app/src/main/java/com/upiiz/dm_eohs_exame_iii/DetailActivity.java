package com.upiiz.dm_eohs_exame_iii;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.upiiz.dm_eohs_exame_iii.model.Product;

import java.io.Serializable;
import java.text.NumberFormat;
import java.util.Locale;

public class DetailActivity extends AppCompatActivity {

    private static final String EXTRA_PRODUCT = "extra_product";

    private final NumberFormat currencyFormatter = NumberFormat.getCurrencyInstance(Locale.US);

    private MaterialToolbar toolbar;
    private ImageView ivDetailImage;
    private TextView tvDetailTitle;
    private TextView tvDetailPrice;
    private TextView tvDetailCategory;
    private TextView tvDetailBrand;
    private TextView tvDetailRating;
    private TextView tvDetailDescription;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_detail);

        applyWindowInsets();
        bindViews();
        setupToolbar();

        Product product = readProduct();
        if (product == null) {
            Toast.makeText(this, R.string.error_product_not_found, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindProduct(product);
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.detailRoot), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        ivDetailImage = findViewById(R.id.ivDetailImage);
        tvDetailTitle = findViewById(R.id.tvDetailTitle);
        tvDetailPrice = findViewById(R.id.tvDetailPrice);
        tvDetailCategory = findViewById(R.id.tvDetailCategory);
        tvDetailBrand = findViewById(R.id.tvDetailBrand);
        tvDetailRating = findViewById(R.id.tvDetailRating);
        tvDetailDescription = findViewById(R.id.tvDetailDescription);
    }

    private void setupToolbar() {
        toolbar.setNavigationContentDescription(R.string.back_content_description);
        toolbar.setNavigationOnClickListener(view -> finish());
    }

    @SuppressWarnings("deprecation")
    private Product readProduct() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return getIntent().getSerializableExtra(EXTRA_PRODUCT, Product.class);
        }

        Serializable extra = getIntent().getSerializableExtra(EXTRA_PRODUCT);
        return extra instanceof Product ? (Product) extra : null;
    }

    private void bindProduct(Product product) {
        tvDetailTitle.setText(product.getTitle());
        tvDetailPrice.setText(currencyFormatter.format(product.getPrice()));
        tvDetailCategory.setText(getString(
                R.string.product_category,
                capitalize(product.getCategory())
        ));

        String brand = product.getBrand() != null ? product.getBrand().trim() : "";
        if (brand.isEmpty()) {
            brand = getString(R.string.no_brand);
        }
        tvDetailBrand.setText(getString(R.string.product_brand, brand));

        tvDetailRating.setText(getString(
                R.string.product_rating,
                String.format(Locale.US, "%.1f / 5.0", product.getRating())
        ));
        tvDetailDescription.setText(product.getDescription());
        ivDetailImage.setContentDescription(getString(
                R.string.product_image_content_description,
                product.getTitle()
        ));

        Glide.with(this)
                .load(product.getThumbnail())
                .placeholder(R.drawable.bg_image_placeholder)
                .error(R.drawable.bg_image_placeholder)
                .centerCrop()
                .into(ivDetailImage);
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    public static Intent newIntent(Context context, Product product) {
        return new Intent(context, DetailActivity.class)
                .putExtra(EXTRA_PRODUCT, product);
    }
}
