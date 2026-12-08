package com.zunotech.app.activity;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.MenuItem;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.facebook.shimmer.ShimmerFrameLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.squareup.picasso.Picasso;

import java.util.ArrayList;
import java.util.Objects;

import com.zunotech.app.R;
import com.zunotech.app.adapter.AdapterBlogComment;
import com.zunotech.app.adapter.AdapterBlogPost;
import com.zunotech.app.callback.Callback;
import com.zunotech.app.callback.Callback;
import com.zunotech.app.callback.Method;
import com.zunotech.app.executor.LoadBlogComments;
import com.zunotech.app.executor.LoadBlogPost;
import com.zunotech.app.executor.LoadBlogPosts;
import com.zunotech.app.executor.LoadStatus;
import com.zunotech.app.interfaces.BlogCommentsListener;
import com.zunotech.app.interfaces.BlogPostDetailListener;
import com.zunotech.app.interfaces.BlogPostsListener;
import com.zunotech.app.interfaces.SuccessListener;
import com.zunotech.app.item.ItemBlogComment;
import com.zunotech.app.item.ItemBlogPost;
import com.zunotech.app.item.ItemBlogTag;
import com.zunotech.app.utils.IfSupported;
import com.zunotech.app.utils.helper.Helper;
import com.zunotech.app.utils.helper.SPHelper;

public class BlogPostActivity extends AppCompatActivity {

    public static final String EXTRA_POST_ID = "post_id";

    private Helper helper;
    private SPHelper spHelper;
    private String postId;
    private String deviceId;
    private boolean isSaved = false;

    // Views
    private ImageView ivCover;
    private ShimmerFrameLayout shimmerDetail;
    private LinearLayout llContent;
    private TextView tvCategory, tvReadTime, tvTitle, tvAuthor, tvViews;
    private WebView wvContent;
    private ChipGroup cgTags;
    private MaterialButton btnSave, btnShare;
    private ProgressBar pbComments;
    private RecyclerView rvComments, rvRelated;
    private TextView tvRelatedTitle;
    private TextInputEditText etCommentName, etCommentBody;

    private ArrayList<ItemBlogComment> commentList = new ArrayList<>();
    private ArrayList<ItemBlogPost>    relatedList  = new ArrayList<>();
    private AdapterBlogComment commentAdapter;
    private AdapterBlogPost    relatedAdapter;
    private RelativeLayout rlNativeAdPost;
    private RelativeLayout rlNativeAdRelated;

    @SuppressLint("HardwareIds")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        IfSupported.applyTheme(this);
        setContentView(R.layout.activity_blog_post);

        helper   = new Helper(this);
        spHelper = new SPHelper(this);
        postId   = getIntent().getStringExtra(EXTRA_POST_ID);

        // Use Android ID as a stable device identifier for saves (no user accounts)
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("");
        }

        bindViews();
        setupRecyclers();
        loadPost();

        // Banner ad
        LinearLayout adView = findViewById(R.id.ll_adView);
        helper.showBannerAd(adView, Callback.PAGE_POST_DETAILS);
        loadNativeAds();
    }

    private void bindViews() {
        ivCover       = findViewById(R.id.iv_blog_cover);
        shimmerDetail = findViewById(R.id.shimmer_blog_detail);
        llContent     = findViewById(R.id.ll_blog_content);
        tvCategory    = findViewById(R.id.tv_category);
        tvReadTime    = findViewById(R.id.tv_read_time);
        tvTitle       = findViewById(R.id.tv_title);
        tvAuthor      = findViewById(R.id.tv_author);
        tvViews       = findViewById(R.id.tv_views);
        wvContent     = findViewById(R.id.wv_content);
        cgTags        = findViewById(R.id.cg_tags);
        btnSave       = findViewById(R.id.btn_save);
        btnShare      = findViewById(R.id.btn_share);
        pbComments    = findViewById(R.id.pb_comments);
        rvComments    = findViewById(R.id.rv_comments);
        rvRelated     = findViewById(R.id.rv_related);
        tvRelatedTitle = findViewById(R.id.tv_related_title);
        etCommentName = findViewById(R.id.et_comment_name);
        etCommentBody = findViewById(R.id.et_comment_body);
        rlNativeAdPost    = findViewById(R.id.rl_native_ad_post);
        rlNativeAdRelated = findViewById(R.id.rl_native_ad_related);

        MaterialButton btnSubmit = findViewById(R.id.btn_submit_comment);
        btnSubmit.setOnClickListener(v -> submitComment());
    }

    private void setupRecyclers() {
        // Comments
        commentAdapter = new AdapterBlogComment(this, commentList);
        rvComments.setLayoutManager(new LinearLayoutManager(this));
        rvComments.setItemAnimator(new DefaultItemAnimator());
        rvComments.setAdapter(commentAdapter);

        // Related posts — hide footer immediately since related posts are loaded
        // all at once (not paginated); avoids a permanent spinner at the bottom
        relatedAdapter = new AdapterBlogPost(this, relatedList, pos -> {
            Intent i = new Intent(this, BlogPostActivity.class);
            i.putExtra(EXTRA_POST_ID, relatedList.get(pos).getId());
            startActivity(i);
        });
        relatedAdapter.hideFooter();
        rvRelated.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvRelated.setItemAnimator(new DefaultItemAnimator());
        rvRelated.setAdapter(relatedAdapter);
    }

    private void loadPost() {
        if (!helper.isNetworkAvailable()) {
            Toast.makeText(this, getString(R.string.err_internet_not_connected), Toast.LENGTH_SHORT).show();
            return;
        }

        new LoadBlogPost(new BlogPostDetailListener() {
            @Override public void onStart() {
                shimmerDetail.setVisibility(View.VISIBLE);
                shimmerDetail.startShimmer();
                llContent.setVisibility(View.GONE);
            }
            @Override public void onEnd(String success, String message, ItemBlogPost post) {
                shimmerDetail.stopShimmer();
                shimmerDetail.setVisibility(View.GONE);
                if ("1".equals(success) && post != null) {
                    bindPost(post);
                } else {
                    Toast.makeText(BlogPostActivity.this, message, Toast.LENGTH_SHORT).show();
                    finish();
                }
            }
        }, helper.getAPIRequest(
            Method.METHOD_BLOG_POST, 0, postId, "", "", "", deviceId,
            "", "", "", "", "", "", null
        )).execute();
    }

    private void loadNativeAds() {
        if (!helper.canLoadNativeAds(this, Callback.PAGE_NATIVE_POST)
                || !Callback.getAdConfig().shouldRequest(com.zunotech.app.utils.advertising.AdFormat.NATIVE)) {
            return;
        }
        com.google.android.gms.ads.AdLoader adLoader = new com.google.android.gms.ads.AdLoader.Builder(
                this, Callback.getAdmobNativeAdID())
            .forNativeAd(nativeAd -> {
                if (isDestroyed() || isFinishing()) { nativeAd.destroy(); return; }
                RelativeLayout target = (rlNativeAdPost.getChildCount() == 0) ? rlNativeAdPost : rlNativeAdRelated;
                if (target.getChildCount() > 0) return;
                com.google.android.gms.ads.nativead.NativeAdView adView =
                        (com.google.android.gms.ads.nativead.NativeAdView)
                        getLayoutInflater().inflate(R.layout.layout_native_ad_admob, null);
                populateNativeAdView(nativeAd, adView);
                target.addView(adView);
                target.setVisibility(android.view.View.VISIBLE);
            })
            .build();
        adLoader.loadAds(new com.google.android.gms.ads.AdRequest.Builder().build(), 2);
    }

    private void populateNativeAdView(com.google.android.gms.ads.nativead.NativeAd nativeAd,
                                      com.google.android.gms.ads.nativead.NativeAdView adView) {
        com.google.android.gms.ads.nativead.MediaView mediaView = adView.findViewById(R.id.ad_media);
        adView.setMediaView(mediaView);
        adView.setHeadlineView(adView.findViewById(R.id.ad_headline));
        adView.setBodyView(adView.findViewById(R.id.ad_body));
        adView.setCallToActionView(adView.findViewById(R.id.ad_call_to_action));
        adView.setIconView(adView.findViewById(R.id.ad_icon));
        adView.setPriceView(adView.findViewById(R.id.ad_price));
        adView.setStarRatingView(adView.findViewById(R.id.ad_stars));
        adView.setStoreView(adView.findViewById(R.id.ad_store));
        adView.setAdvertiserView(adView.findViewById(R.id.ad_advertiser));
        ((android.widget.TextView) adView.getHeadlineView()).setText(nativeAd.getHeadline());
        if (nativeAd.getBody() != null && adView.getBodyView() != null) { adView.getBodyView().setVisibility(android.view.View.VISIBLE); ((android.widget.TextView) adView.getBodyView()).setText(nativeAd.getBody()); } else if (adView.getBodyView() != null) { adView.getBodyView().setVisibility(android.view.View.INVISIBLE); }
        if (nativeAd.getCallToAction() != null && adView.getCallToActionView() != null) { adView.getCallToActionView().setVisibility(android.view.View.VISIBLE); ((android.widget.Button) adView.getCallToActionView()).setText(nativeAd.getCallToAction()); } else if (adView.getCallToActionView() != null) { adView.getCallToActionView().setVisibility(android.view.View.INVISIBLE); }
        if (nativeAd.getIcon() != null && adView.getIconView() != null) { adView.getIconView().setVisibility(android.view.View.VISIBLE); ((android.widget.ImageView) adView.getIconView()).setImageDrawable(nativeAd.getIcon().getDrawable()); } else if (adView.getIconView() != null) { adView.getIconView().setVisibility(android.view.View.GONE); }
        if (nativeAd.getStarRating() != null && adView.getStarRatingView() != null) { adView.getStarRatingView().setVisibility(android.view.View.VISIBLE); ((android.widget.RatingBar) adView.getStarRatingView()).setRating(nativeAd.getStarRating().floatValue()); } else if (adView.getStarRatingView() != null) { adView.getStarRatingView().setVisibility(android.view.View.INVISIBLE); }
        if (nativeAd.getPrice() != null && adView.getPriceView() != null) { adView.getPriceView().setVisibility(android.view.View.VISIBLE); ((android.widget.TextView) adView.getPriceView()).setText(nativeAd.getPrice()); } else if (adView.getPriceView() != null) { adView.getPriceView().setVisibility(android.view.View.INVISIBLE); }
        if (nativeAd.getStore() != null && adView.getStoreView() != null) { adView.getStoreView().setVisibility(android.view.View.VISIBLE); ((android.widget.TextView) adView.getStoreView()).setText(nativeAd.getStore()); } else if (adView.getStoreView() != null) { adView.getStoreView().setVisibility(android.view.View.INVISIBLE); }
        if (nativeAd.getAdvertiser() != null && adView.getAdvertiserView() != null) { adView.getAdvertiserView().setVisibility(android.view.View.VISIBLE); ((android.widget.TextView) adView.getAdvertiserView()).setText(nativeAd.getAdvertiser()); } else if (adView.getAdvertiserView() != null) { adView.getAdvertiserView().setVisibility(android.view.View.INVISIBLE); }
        adView.setNativeAd(nativeAd);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void bindPost(ItemBlogPost post) {
        this.isSaved = post.isSaved();

        if (getSupportActionBar() != null) getSupportActionBar().setTitle(post.getTitle());

        // Cover image
        String img = post.getFeaturedImage();
        if (img != null && !img.isEmpty() && !img.equals("null")) {
            Picasso.get().load(img).placeholder(R.drawable.material_design_default).into(ivCover);
        }

        tvCategory.setText(post.getCategoryName());
        tvReadTime.setText(post.getReadingTime() + " min read");
        tvTitle.setText(post.getTitle());
        tvAuthor.setText("By " + post.getAuthorName());
        tvViews.setText(post.getTotalViews() + " views");

        // Render rich HTML content in WebView
        WebSettings ws = wvContent.getSettings();
        ws.setJavaScriptEnabled(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);
        String html = buildContentHtml(post.getContent());
        wvContent.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        wvContent.setBackgroundColor(Color.TRANSPARENT);

        // Tags
        cgTags.removeAllViews();
        for (ItemBlogTag tag : post.getTags()) {
            Chip chip = new Chip(this);
            chip.setText(tag.getName());
            chip.setClickable(true);
            cgTags.addView(chip);
        }

        // Save button
        updateSaveButton();
        btnSave.setOnClickListener(v -> toggleSave(post.getId()));

        // Share
        btnShare.setOnClickListener(v -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_SUBJECT, post.getTitle());
            share.putExtra(Intent.EXTRA_TEXT, post.getTitle() + "\n\n" + post.getExcerpt());
            startActivity(Intent.createChooser(share, getString(R.string.share)));
        });

        // Related posts
        if (!post.getRelated().isEmpty()) {
            tvRelatedTitle.setVisibility(View.VISIBLE);
            relatedList.addAll(post.getRelated());
            relatedAdapter.hideFooter();
            relatedAdapter.notifyDataSetChanged();
        }

        llContent.setVisibility(View.VISIBLE);

        // Load comments
        loadComments();
    }

    private String buildContentHtml(String content) {
        // Minimal responsive HTML wrapper — respects system dark mode via CSS media query
        return "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>"
            + "body{margin:0;padding:0;font-family:sans-serif;font-size:15px;line-height:1.7;word-wrap:break-word;}"
            + "img{max-width:100%;height:auto;}"
            + "p{margin-bottom:0.8em;}h2,h3{font-weight:700;margin:1em 0 0.4em;}"
            + "a{color:#1565C0;}"
            + "@media(prefers-color-scheme:dark){body{background:#0A0D12;color:#F0F4F8;}a{color:#42A5F5;}}"
            + "</style></head><body>"
            + content
            + "</body></html>";
    }

    private void loadComments() {
        pbComments.setVisibility(View.VISIBLE);
        new LoadBlogComments(new BlogCommentsListener() {
            @Override public void onStart() {}
            @Override public void onEnd(String success, String message, ArrayList<ItemBlogComment> comments) {
                pbComments.setVisibility(View.GONE);
                if ("1".equals(success) && !comments.isEmpty()) {
                    commentList.addAll(comments);
                    commentAdapter.notifyDataSetChanged();
                }
            }
        }, helper.getAPIRequest(
            Method.METHOD_BLOG_COMMENTS, 1, postId, "", "", "", "",
            "", "", "", "", "", "", null
        )).execute();
    }

    private void submitComment() {
        String name    = Objects.requireNonNull(etCommentName.getText()).toString().trim();
        String content = Objects.requireNonNull(etCommentBody.getText()).toString().trim();

        if (name.isEmpty()) {
            etCommentName.setError(getString(R.string.err_field_required));
            return;
        }
        if (content.isEmpty()) {
            etCommentBody.setError(getString(R.string.err_field_required));
            return;
        }

        new LoadStatus(new SuccessListener() {
            @Override public void onStart() {}
            @Override public void onEnd(String success, String verifyStatus, String message) {
                // success = network result ("1"/"0"), verifyStatus = API success field
                if ("1".equals(success) && "1".equals(verifyStatus)) {
                    Toast.makeText(BlogPostActivity.this,
                        message.isEmpty() ? getString(R.string.submit_comment) : message,
                        Toast.LENGTH_LONG).show();
                    etCommentName.setText("");
                    etCommentBody.setText("");
                } else if ("1".equals(success)) {
                    // Network ok but API returned an error
                    Toast.makeText(BlogPostActivity.this,
                        message.isEmpty() ? getString(R.string.err_server) : message,
                        Toast.LENGTH_SHORT).show();
                } else {
                    // doInBackground returned "0" — network/connection error
                    Toast.makeText(BlogPostActivity.this,
                        getString(R.string.err_server_not_connected),
                        Toast.LENGTH_SHORT).show();
                }
            }
        }, helper.getAPIRequest(
            Method.METHOD_BLOG_COMMENT_POST, 0, postId, "",
            "", content, deviceId,
            name, "", "", "", "", "", null
        )).execute();
    }

    private void toggleSave(String id) {
        new LoadStatus(new SuccessListener() {
            @Override public void onStart() {}
            @Override public void onEnd(String success, String verifyStatus, String message) {
                if ("1".equals(success)) {
                    // success=1 means "saved", success=2 means "removed"
                    isSaved = "1".equals(verifyStatus);
                    updateSaveButton();
                    Toast.makeText(BlogPostActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            }
        }, helper.getAPIRequest(
            Method.METHOD_SAVE_POST, 0, id, "", "", "", deviceId,
            "", "", "", "", "", "", null
        )).execute();
    }

    private void updateSaveButton() {
        btnSave.setText(isSaved ? R.string.unsave : R.string.save);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) { onBackPressed(); return true; }
        return super.onOptionsItemSelected(item);
    }
}
