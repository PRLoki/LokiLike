/*
 * Copyright (C) 2025 Răzvan Albu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.sheet.drawer.search;

import android.Manifest;
import android.animation.LayoutTransition;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.widget.PreEventNestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.divider.MaterialDividerItemDecoration;
import com.stario.launcher.R;
import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.sheet.drawer.search.recyclers.OnSearchRecyclerVisibilityChangeListener;
import com.stario.launcher.sheet.drawer.search.recyclers.SearchRecyclerItemAnimator;
import com.stario.launcher.sheet.drawer.search.recyclers.adapters.AppAdapter;
import com.stario.launcher.sheet.drawer.search.recyclers.adapters.suggestions.OptionAdapter;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.common.FadingEdgeLayout;
import com.stario.launcher.ui.keyboard.ImeAnimationController;
import com.stario.launcher.ui.keyboard.KeyboardHeightProvider;
import com.stario.launcher.ui.recyclers.DividerItemDecorator;
import com.stario.launcher.ui.utils.HomeWatcher;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.ui.utils.animation.Animation;
import com.stario.launcher.ui.utils.animation.KeyboardAnimationHelper;
import com.stario.launcher.utils.Utils;

import java.util.concurrent.atomic.AtomicBoolean;

public class SearchFragment extends Fragment {
    private static final int SCROLL_STOP_TIMEOUT = 50;

    public static final String TAG = "SearchFragment";
    public static final String SEARCH_HIDDEN_APPS = "com.stario.SEARCH_HIDDEN_APPS";
    public static final int MAX_APP_QUERY_ITEMS = 4;

    private SearchLayoutTransition searchLayoutTransition;
    private KeyboardHeightProvider heightProvider;
    private ImeAnimationController controller;
    private KeyPreImeListeningEditText search;
    private ConstraintLayout searchContainer;
    private ThemedActivity activity;
    private HomeWatcher homeWatcher;
    private RecyclerView options;
    private RecyclerView apps;
    private AppAdapter appAdapter;
    private ViewGroup content;
    private View base;
    private boolean contactsPermissionRequested;
    private boolean searchInProgress;
    private int searchRequestId;

    public SearchFragment() {
        super();

        if (Utils.isMinimumSDK(Build.VERSION_CODES.R)) {
            this.controller = new ImeAnimationController();
        }
    }

    @Override
    public void onAttach(@NonNull Context context) {
        if (!(context instanceof ThemedActivity)) {
            throw new RuntimeException("Parent activity is not of type ThemedActivity.");
        }

        activity = (ThemedActivity) context;
        activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);

        homeWatcher = new HomeWatcher(context);
        homeWatcher.setOnHomePressedListener(() -> {
            if (search != null) {
                UiUtils.hideKeyboard(search);
            }
        });

        super.onAttach(context);
    }

    @Override
    public void onDetach() {
        if (Utils.isMinimumSDK(Build.VERSION_CODES.R)) {
            controller.finish();
        } else {
            UiUtils.hideKeyboard(search);
        }

        super.onDetach();

        if (activity != null) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }

        activity = null;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        postponeEnterTransition();

        View root = inflater.inflate(R.layout.search, container, false);

        root.setOnTouchListener((v, event) -> true);

        heightProvider = new KeyboardHeightProvider(activity);

        PreEventNestedScrollView scrollView = root.findViewById(R.id.scroller);
        FadingEdgeLayout fader = root.findViewById(R.id.fader);
        searchContainer = root.findViewById(R.id.search_container);
        search = root.findViewById(R.id.search);
        content = root.findViewById(R.id.content);
        base = root.findViewById(R.id.base);

        searchLayoutTransition = new SearchLayoutTransition();
        LayoutTransition nativeTransitionCast = searchLayoutTransition.getUnrefinedTransition();

        nativeTransitionCast.setDuration(LayoutTransition.CHANGING, Animation.MEDIUM.getDuration());

        content.setLayoutTransition(nativeTransitionCast);

        apps = root.findViewById(R.id.apps);

        GridLayoutManager gridLayoutManager = new GridLayoutManager(activity, MAX_APP_QUERY_ITEMS);

        apps.setLayoutManager(gridLayoutManager);
        apps.setItemAnimator(null);

        appAdapter = new AppAdapter(activity);

        apps.setAdapter(appAdapter);

        options = root.findViewById(R.id.options);

        options.setClipToOutline(true);

        LinearLayoutManager optionsLinearLayoutManager = new LinearLayoutManager(activity);

        options.setLayoutManager(optionsLinearLayoutManager);
        options.addItemDecoration(new DividerItemDecorator(activity, MaterialDividerItemDecoration.VERTICAL));
        options.setItemAnimator(new SearchRecyclerItemAnimator(Animation.MEDIUM));

        OptionAdapter optionAdapter = new OptionAdapter(activity);
        optionAdapter.setOnVisibilityChangeListener(new OnSearchRecyclerVisibilityChangeListener(searchLayoutTransition));

        options.setAdapter(optionAdapter);

        search.setFocusable(true);
        search.setFocusableInTouchMode(true);
        search.setShowSoftInputOnFocus(true);
        search.setInputType(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS |
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);

        Measurements.addStatusBarListener(value -> {
            scrollView.setPadding(scrollView.getPaddingLeft(),
                    value + Measurements.getDefaultPadding(),
                    scrollView.getPaddingRight(), scrollView.getPaddingBottom());

            fader.setFadeSizes(value, 0,
                    Measurements.getNavHeight() + Measurements.getDefaultPadding() +
                            search.getMeasuredHeight(), 0);
        });

        Measurements.addNavListener(value -> {
            scrollView.setPadding(scrollView.getPaddingLeft(), scrollView.getPaddingTop(),
                    scrollView.getPaddingRight(), value +
                            Measurements.getDefaultPadding() + search.getMeasuredHeight());

            ((ViewGroup.MarginLayoutParams) search.getLayoutParams()).bottomMargin =
                    value + (Utils.isMinimumSDK(Build.VERSION_CODES.R) ? 0 : heightProvider.getKeyboardHeight());
            search.requestLayout();

            fader.setFadeSizes(Measurements.getSysUIHeight(), 0,
                    value + Measurements.getDefaultPadding() +
                            search.getMeasuredHeight(), 0);
        });

        search.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            fader.setFadeSizes(Measurements.getSysUIHeight(), 0,
                    Measurements.getNavHeight() + Measurements.getDefaultPadding() +
                            search.getMeasuredHeight(), 0);

            scrollView.setPadding(scrollView.getPaddingLeft(), scrollView.getPaddingTop(),
                    scrollView.getPaddingRight(), Measurements.getNavHeight() +
                            Measurements.getDefaultPadding() + search.getMeasuredHeight());
        });

        heightProvider.start();

        if (Utils.isMinimumSDK(Build.VERSION_CODES.R)) {
            AtomicBoolean isTouching = new AtomicBoolean(false);
            Runnable scrollStopCallback = () -> {
                if (!controller.isSettleAnimationInProgress()) {
                    controller.finish();
                }
            };

            scrollView.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_UP ||
                        event.getAction() == MotionEvent.ACTION_CANCEL) {
                    scrollView.postDelayed(scrollStopCallback, SCROLL_STOP_TIMEOUT);
                    isTouching.set(false);
                } else {
                    scrollView.removeCallbacks(scrollStopCallback);
                    isTouching.set(true);
                }

                return false;
            });

            scrollView.setOnPreScrollListener(new PreEventNestedScrollView.PreEvent() {
                private final Runnable flingStop;

                private boolean intercepted;
                private int flingDistance;

                {
                    this.intercepted = false;
                    this.flingDistance = 0;
                    this.flingStop = new Runnable() {
                        @Override
                        public void run() {
                            if (!controller.isSettleAnimationInProgress()) {
                                controller.finish(0);
                            }
                        }
                    };
                }

                @Override
                public boolean onPreScroll(int delta) {
                    if (controller.isRequestPending() ||
                            controller.isAnimationControlDisallowed() ||
                            controller.isSettleAnimationInProgress()) {
                        return true;
                    }

                    scrollView.removeCallbacks(scrollStopCallback);
                    scrollView.removeCallbacks(flingStop);

                    if (delta != 0 && !controller.isAnimationInProgress()) {
                        controller.startControlRequest(search);
                        search.requestFocus();
                        return true;
                    }

                    intercepted = false;

                    if (controller.isAnimationInProgress()) {
                        if (delta < 0 && !controller.isCurrentPositionFullyHidden()) {
                            controller.insetBy(-delta);
                            intercepted = true;
                        }

                        if (delta > 0 && scrollView.getScrollY() == 0 &&
                                !controller.isCurrentPositionFullyShown()) {
                            controller.insetBy(-delta);
                            intercepted = true;
                        }
                    }

                    if (!intercepted) {
                        consumeFlingDistance(delta);

                        if (flingDistance != 0) {
                            if (scrollView.getScrollY() - delta < 0) {
                                if (controller.isAnimationInProgress()) {
                                    controller.finish(scrollView.getSplineFlingVelocity(flingDistance));
                                }

                                flingDistance = 0;
                            } else if (flingDistance < 0 &&
                                    (content.getMeasuredHeight() + scrollView.getPaddingBottom() +
                                            scrollView.getPaddingTop() - scrollView.getMeasuredHeight()) <
                                            (scrollView.getScrollY() - delta)) {
                                if (controller.isAnimationInProgress()) {
                                    controller.finish(scrollView.getSplineFlingVelocity(flingDistance));
                                }

                                flingDistance = 0;
                            }
                        } else if (!isTouching.get() &&
                                controller.isAnimationInProgress()) {
                            scrollView.postDelayed(flingStop, SCROLL_STOP_TIMEOUT);
                        }
                    }

                    return intercepted;
                }

                @Override
                public boolean onPreFling(int velocity) {
                    if (controller.isRequestPending() ||
                            controller.isAnimationControlDisallowed() ||
                            controller.isSettleAnimationInProgress()) {
                        return true;
                    }

                    if (intercepted) {
                        controller.finish(-velocity);
                        flingDistance = 0;

                        return true;
                    } else if (velocity > 0) {
                        flingDistance = -scrollView.getSplineFlingDistance(velocity);
                    } else if (velocity < 0 && scrollView.getScrollY() > 0) {
                        flingDistance = scrollView.getSplineFlingDistance(velocity);
                    }

                    return false;
                }

                private void consumeFlingDistance(int distance) {
                    if (flingDistance == 0
                            || (distance > 0 && flingDistance < 0)
                            || (distance < 0 && flingDistance > 0)) {
                        flingDistance = 0;
                        return;
                    }

                    flingDistance = flingDistance > 0 ?
                            Math.max(0, flingDistance - distance)
                            : Math.min(0, flingDistance - distance);
                }
            });

            KeyboardAnimationHelper.configureKeyboardAnimator(root, heightProvider,
                    controller, (translation) -> {
                        content.setTranslationY(-translation);
                        searchContainer.setTranslationY(translation);
                    });
        } else {
            heightProvider.addKeyboardHeightListener((height) -> {
                searchLayoutTransition.setAnimate(false);

                if (UiUtils.isKeyboardVisible(getView())) {
                    scrollView.smoothScrollTo(0, 0, Animation.LONG.getDuration());
                }

                content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(),
                        height);

                ((ViewGroup.MarginLayoutParams) search.getLayoutParams()).bottomMargin =
                        height + Measurements.getNavHeight();
                search.requestLayout();

                search.post(() -> searchLayoutTransition.setAnimate(true));
            });
        }

        search.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                if (base.getVisibility() == View.VISIBLE) {
                    return submitSearch();
                }
            }

            return false;
        });

        if (!Utils.isMinimumSDK(Build.VERSION_CODES.TIRAMISU)) {
            search.addOnKeyUp(KeyEvent.KEYCODE_BACK, this::onBackPressed);
        }

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                searchRequestId++;
                searchInProgress = false;

                scrollView.smoothScrollTo(0, 0, Animation.LONG.getDuration());

                String query = editable.toString();
                String filteredQuery = query.replaceAll("(\\r\\n|\\r|\\n)", "");

                if (filteredQuery.equals(query)) {
                    if (base.getVisibility() == View.VISIBLE) {
                        appAdapter.update(query);
                        optionAdapter.update(query);
                    }
                } else {
                    search.setText(filteredQuery);
                }
            }
        });

        root.post(() -> {
            InputMethodManager inputMethodManager = (InputMethodManager)
                    activity.getSystemService(Context.INPUT_METHOD_SERVICE);

            if (inputMethodManager != null) {
                inputMethodManager.restartInput(search);
                UiUtils.hideKeyboard(search);
            }

            startPostponedEnterTransition();

            search.post(new Runnable() {
                @Override
                public void run() {
                    UiUtils.showKeyboard(search);

                    if (!UiUtils.isKeyboardVisible(search)) {
                        search.post(this);
                    }
                }
            });
        });

        return root;
    }

    private boolean submitSearch() {
        if (searchInProgress) {
            return true;
        }

        if (activity == null || search == null) {
            return false;
        }

        Editable editable = search.getText();
        if (editable == null) {
            return false;
        }

        String query = editable.toString().trim();
        if (query.isEmpty()) {
            return false;
        }

        final int requestId = ++searchRequestId;
        boolean includeHidden = activity.getApplicationContext()
                .getSharedPreferences(Entry.SEARCH)
                .getBoolean(SEARCH_HIDDEN_APPS, false);

        LauncherApplication application = LocalSearch.findApplication(activity, query, includeHidden);
        if (application != null) {
            application.launch(activity);

            return true;
        }

        int setting = LocalSearch.findSetting(activity, query);
        if (setting != 0) {
            LocalSearch.openSetting(activity, setting);

            return true;
        }

        searchInProgress = true;

        if (activity.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED) {
            findContact(query, requestId);
        } else if (!contactsPermissionRequested && appAdapter.getFirstResult() == null) {
            contactsPermissionRequested = true;
            activity.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},
                    grantResults -> {
                        if (grantResults.length > 0 &&
                                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                            findContact(query, requestId);
                        } else {
                            finishSearch(query, null, requestId);
                        }
                    });
        } else {
            finishSearch(query, null, requestId);
        }

        return true;
    }

    private void findContact(String query, int requestId) {
        if (activity == null) {
            finishSearch(query, null, requestId);

            return;
        }

        Context context = activity.getApplicationContext();
        Utils.submitTask(() -> {
            Uri contact = LocalSearch.findContact(context, query);
            UiUtils.post(() -> finishSearch(query, contact, requestId));
        });
    }

    private void finishSearch(String query, @Nullable Uri contact, int requestId) {
        if (requestId != searchRequestId) {
            return;
        }

        searchInProgress = false;

        if (activity == null || !isAdded() || getView() == null) {
            return;
        }

        if (contact != null && LocalSearch.openContact(activity, contact)) {
            return;
        }

        LauncherApplication firstResult = appAdapter.getFirstResult();
        if (firstResult != null) {
            firstResult.launch(activity);

            return;
        }

        if (!LocalSearch.openWebSearch(activity, query)) {
            Toast.makeText(activity, R.string.something_went_wrong, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroyView() {
        options.setAdapter(null);
        apps.setAdapter(null);

        super.onDestroyView();
    }

    /**
     * @return {@code true} if this instance wants to prevent the back event
     */
    public boolean onBackPressed() {
        if (!UiUtils.isKeyboardVisible(getView())) {
            return false;
        }

        UiUtils.hideKeyboard(search);

        return true;
    }

    @Override
    public void onStart() {
        homeWatcher.startWatch();

        super.onStart();
    }

    @Override
    public void onStop() {
        searchRequestId++;
        searchInProgress = false;

        homeWatcher.stopWatch();
        UiUtils.hideKeyboard(search);

        super.onStop();

        search.setText(null);
        base.setVisibility(View.VISIBLE);
    }

    @Override
    public void onResume() {
        super.onResume();

        SearchEngine engine = SearchEngine.getEngine(activity.getApplicationContext());
        search.setCompoundDrawablesWithIntrinsicBounds(
                engine.getDrawable(activity), null, null, null);
    }

    @Override
    public void onDestroy() {
        if (heightProvider != null) {
            heightProvider.close();
        }

        super.onDestroy();
    }
}