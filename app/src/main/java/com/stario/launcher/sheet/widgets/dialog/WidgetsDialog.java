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

package com.stario.launcher.sheet.widgets.dialog;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityOptions;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.shape.MaterialShapeDrawable;
import com.stario.launcher.R;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.sheet.SheetDialogFragment;
import com.stario.launcher.sheet.SheetType;
import com.stario.launcher.sheet.widgets.Widget;
import com.stario.launcher.sheet.widgets.WidgetSize;
import com.stario.launcher.sheet.widgets.configurator.WidgetConfigurator;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.common.FadingEdgeLayout;
import com.stario.launcher.ui.popup.PopupMenu;
import com.stario.launcher.ui.utils.animation.Animation;
import com.stario.launcher.ui.widgets.WidgetContainer;
import com.stario.launcher.ui.widgets.WidgetGrid;
import com.stario.launcher.ui.widgets.WidgetHost;
import com.stario.launcher.ui.widgets.WidgetScroller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public class WidgetsDialog extends SheetDialogFragment {
    public static final String LOCKED_KEY = "com.stario.WIDGETS_LOCKED";

    private static final String TAG = "WidgetsDialog";
    private static final int HOST_ID = 219672;
    private static final int MAX_COUNT = 15;
    private static final int CONFIGURATION_CODE = 3264614;
    private static final int UNLOCK_HOLD_DURATION = 1500;
    private static final int UNLOCK_HINT_DURATION = 2000;
    private static final float UNLOCK_HOLD_SCALE = 1.2f;
    private static final float UNLOCK_PROGRESS_ALPHA = 0.4f;
    private static final float LOCKED_LABEL_ALPHA = 0.6f;
    private static final int MAX_DRAWABLE_LEVEL = 10000;
    private static int columnSize = 0;

    private ActivityResultLauncher<Intent> bindWidgetRequest;
    private WidgetConfigurator configurator;
    private boolean isConfiguratorVisible;
    private SharedPreferences widgetStore;
    private WidgetSize pendingWidgetSize;
    private AppWidgetManager manager;
    private WidgetScroller scroller;
    private SharedPreferences settings;
    private View addWidgetContainer;
    private MaterialButton lockButton;
    private MaterialButton lockedLabel;
    private View addWidgetButton;
    private View addWidgetSlot;
    private ClipDrawable unlockProgress;
    private boolean isHoldingLock;
    private boolean isUnlockPending;
    private long unlockStartTime;
    private ThemedActivity activity;
    private ViewGroup placeholder;
    private LinearLayout content;
    private WidgetHost host;
    private WidgetGrid grid;

    public WidgetsDialog() {
        super();

        this.isConfiguratorVisible = false;
    }

    public WidgetsDialog(SheetType type) {
        super(type);

        this.isConfiguratorVisible = false;
    }

    public static String getName() {
        return "Widgets";
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);

        this.activity = (ThemedActivity) context;
        this.manager = AppWidgetManager.getInstance(activity);
        this.widgetStore = activity.getApplicationContext()
                .getSharedPreferences(Entry.WIDGETS);
        this.settings = activity.getApplicationContext().getSettings();

        bindWidgetRequest = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        Intent data = result.getData();

                        if (data != null) {
                            int identifier = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);

                            if (identifier != -1 && pendingWidgetSize != null) {
                                setupWidget(manager, identifier, pendingWidgetSize);
                            }
                        }
                    }

                    pendingWidgetSize = null;
                });
    }

    @Override
    public boolean requiresEagerInitialization() {
        return false;
    }

    @SuppressWarnings("ConstantConditions")
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.widget_grid, container, false);

        content = view.findViewById(R.id.content);
        placeholder = view.findViewById(R.id.placeholder);
        grid = view.findViewById(R.id.grid);
        scroller = view.findViewById(R.id.scroller);
        addWidgetContainer = view.findViewById(R.id.add_widget_container);
        FadingEdgeLayout fader = view.findViewById(R.id.fader);

        View.OnClickListener showConfiguratorListener = (v) -> showWidgetPicker();

        placeholder.setOnClickListener(showConfiguratorListener);
        placeholder.findViewById(R.id.add_widget_placeholder)
                .setOnClickListener(showConfiguratorListener);
        addWidgetButton = addWidgetContainer.findViewById(R.id.add_widget);
        addWidgetButton.setOnClickListener(showConfiguratorListener);

        addWidgetSlot = addWidgetContainer.findViewById(R.id.add_widget_slot);
        lockedLabel = addWidgetContainer.findViewById(R.id.widgets_locked);
        lockButton = addWidgetContainer.findViewById(R.id.lock_widgets);
        setupUnlockProgress();
        setupLockButton();

        content.setOnLongClickListener(v -> {
            if (isLocked()) {
                return false;
            }

            showWidgetPicker();

            return true;
        });

        Measurements.addNavListener(value -> {
            fader.setFadeSizes(Measurements.getSysUIHeight() +
                            (Measurements.isLandscape() ? 0 : Measurements.getDefaultPadding()),
                    0, value + Measurements.getDefaultPadding(), 0);

            content.setPadding(content.getPaddingLeft(), content.getPaddingBottom(),
                    content.getPaddingRight(), value);
        });

        Measurements.addStatusBarListener(value -> {
            fader.setFadeSizes(value +
                            (Measurements.isLandscape() ? 0 : Measurements.getDefaultPadding()),
                    0, Measurements.getNavHeight() + Measurements.getDefaultPadding(), 0);

            content.setPadding(content.getPaddingLeft(), value,
                    content.getPaddingRight(), content.getPaddingBottom());
        });

        setOnBackPressed(() -> {
            hide(true);

            return false;
        });

        PriorityQueue<Widget> widgets = new PriorityQueue<>();

        for (int identifier : WidgetsDialog.this.requireWidgetHost().getAppWidgetIds()) {
            if (widgetStore.contains(String.valueOf(identifier))) {
                String serial = widgetStore.getString(String.valueOf(identifier), null);

                Widget widget = Widget.deserialize(serial);

                if (widget != null) {
                    if (widgets.size() < MAX_COUNT) {
                        widgets.add(widget);
                    } else {
                        WidgetsDialog.this.requireWidgetHost().deleteAppWidgetId(identifier);
                    }
                } else {
                    widgetStore.edit().remove(String.valueOf(identifier)).apply();
                }
            } else {
                WidgetsDialog.this.requireWidgetHost()
                        .deleteAppWidgetId(identifier);
            }
        }

        while (!widgets.isEmpty()) {
            AppWidgetManager manager = AppWidgetManager.getInstance(activity);
            Widget widget = widgets.poll();

            if (widget != null) {
                AppWidgetHostView host = createWidgetView(manager, widget);
                grid.attach(host, widget);

                updatePlaceholderVisibility(View.GONE);
            }
        }

        grid.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                columnSize = grid.computeCellSize());

        return view;
    }

    private void updatePlaceholderVisibility(int visibility) {
        placeholder.setVisibility(visibility);

        addWidgetContainer.setVisibility(visibility == View.VISIBLE ? View.GONE : View.VISIBLE);

        updateLockState();
    }

    private boolean isLocked() {
        // Without any widgets there is nothing to protect and no button to unlock the page
        return placeholder.getVisibility() != View.VISIBLE &&
                settings.getBoolean(LOCKED_KEY, false);
    }

    private void setLocked(boolean locked) {
        settings.edit()
                .putBoolean(LOCKED_KEY, locked)
                .apply();

        updateLockState();
    }

    private void setupUnlockProgress() {
        // Same shape and insets as the label itself, revealed from the start edge
        MaterialShapeDrawable shape =
                new MaterialShapeDrawable(lockedLabel.getShapeAppearanceModel());
        shape.setFillColor(ColorStateList.valueOf(MaterialColors.compositeARGBWithAlpha(
                MaterialColors.getColor(lockedLabel,
                        com.google.android.material.R.attr.colorTertiary),
                Math.round(255 * UNLOCK_PROGRESS_ALPHA))));

        unlockProgress = new ClipDrawable(
                new InsetDrawable(shape, 0, lockedLabel.getInsetTop(),
                        0, lockedLabel.getInsetBottom()),
                Gravity.START, ClipDrawable.HORIZONTAL);
        unlockProgress.setLevel(0);

        lockedLabel.setForeground(unlockProgress);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupLockButton() {
        // While locked, touches are consumed below, so a click that gets here
        // comes from an accessibility service or a keyboard, which can't hold
        lockButton.setOnClickListener(v -> {
            Vibrations.getInstance().vibrate();

            setLocked(!isLocked());
        });

        lockButton.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();

            if (action == MotionEvent.ACTION_DOWN) {
                isHoldingLock = isLocked();

                if (isHoldingLock) {
                    startUnlock();
                }

                return isHoldingLock;
            }

            if (!isHoldingLock) {
                return false;
            }

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean releasedEarly = isUnlockPending && action == MotionEvent.ACTION_UP;

                isHoldingLock = false;
                cancelUnlock();

                if (releasedEarly) {
                    showUnlockHint();
                }
            }

            return true;
        });
    }

    // Runs once per frame against the clock instead of using an animator, those
    // jump straight to the end when animations are turned off system-wide
    private final Runnable unlockRunnable = this::updateUnlock;

    private void updateUnlock() {
        float progress = (float) (SystemClock.uptimeMillis() - unlockStartTime) /
                UNLOCK_HOLD_DURATION;

        if (progress >= 1) {
            cancelUnlock();

            Vibrations.getInstance().vibrate();
            setLocked(false);

            return;
        }

        float scale = 1 + (UNLOCK_HOLD_SCALE - 1) * progress;

        unlockProgress.setLevel(Math.round(MAX_DRAWABLE_LEVEL * progress));
        lockButton.setScaleX(scale);
        lockButton.setScaleY(scale);

        lockButton.postOnAnimation(unlockRunnable);
    }

    private final Runnable hideUnlockHintRunnable = () ->
            lockedLabel.setText(R.string.widgets_locked);

    private void startUnlock() {
        isUnlockPending = true;
        unlockStartTime = SystemClock.uptimeMillis();

        lockedLabel.removeCallbacks(hideUnlockHintRunnable);
        lockedLabel.setText(R.string.unlocking);
        lockedLabel.setAlpha(1);

        lockButton.setPressed(true);
        lockButton.animate().cancel();
        lockButton.postOnAnimation(unlockRunnable);
    }

    private void cancelUnlock() {
        isUnlockPending = false;

        lockedLabel.removeCallbacks(hideUnlockHintRunnable);
        lockedLabel.setText(R.string.widgets_locked);
        lockedLabel.setAlpha(LOCKED_LABEL_ALPHA);
        unlockProgress.setLevel(0);

        lockButton.removeCallbacks(unlockRunnable);
        lockButton.setPressed(false);
        lockButton.animate()
                .scaleX(1)
                .scaleY(1)
                .setDuration(Animation.SHORT.getDuration());
    }

    private void showUnlockHint() {
        lockedLabel.removeCallbacks(hideUnlockHintRunnable);
        lockedLabel.setText(R.string.hold_to_unlock);
        lockedLabel.postDelayed(hideUnlockHintRunnable, UNLOCK_HINT_DURATION);
    }

    private void updateLockState() {
        boolean locked = isLocked();

        // The button stays invisible instead of gone to keep the lock in place
        addWidgetSlot.setVisibility(Measurements.isLandscape() ? View.GONE : View.VISIBLE);
        addWidgetButton.setVisibility(locked ? View.INVISIBLE : View.VISIBLE);
        lockedLabel.setVisibility(locked ? View.VISIBLE : View.INVISIBLE);

        lockButton.setIconResource(locked ? R.drawable.ic_lock : R.drawable.ic_lock_open);
        lockButton.setContentDescription(getResources().getString(
                locked ? R.string.unlock_widgets : R.string.lock_widgets));

        for (int index = 0; index < grid.getChildCount(); index++) {
            ((WidgetContainer) grid.getChildAt(index)).setEditable(!locked);
        }
    }

    public static int getWidgetCellSize() {
        return columnSize;
    }

    private void showWidgetPicker() {
        if (configurator == null) {
            configurator = new WidgetConfigurator(activity, this::addWidget);

            configurator.setOnDismissListener(dialog -> isConfiguratorVisible = false);
        }

        if (!isConfiguratorVisible) {
            configurator.show();
            isConfiguratorVisible = true;
        }
    }

    private void addWidget(AppWidgetProviderInfo info, WidgetSize size) {
        if (grid.getChildCount() <= MAX_COUNT) {
            int identifier = requireWidgetHost().allocateAppWidgetId();
            boolean allowed = manager.bindAppWidgetIdIfAllowed(identifier, info.getProfile(), info.provider, null);

            if (!allowed) {
                if (bindWidgetRequest != null) {
                    Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);

                    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, identifier);
                    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);

                    pendingWidgetSize = size;
                    bindWidgetRequest.launch(intent);
                }
            } else {
                setupWidget(manager, identifier, size);
            }
        }

        configurator.dismiss();
    }

    private void setupWidget(AppWidgetManager manager, int identifier, WidgetSize size) {
        Widget widget = new Widget(identifier, grid.allocatePosition(), size);
        AppWidgetHostView host = createWidgetView(manager, widget);

        if (host.getAppWidgetInfo().configure == null) {
            completeWidgetSetup(widget, host);
        } else {
            try {
                boolean result = activity.addOnActivityResultListener(CONFIGURATION_CODE,
                        (resultCode, intent) -> {
                            if (resultCode == Activity.RESULT_OK) {
                                completeWidgetSetup(widget, host);
                                host.forceLayout();
                            } else {
                                requireWidgetHost().deleteAppWidgetId(host.getAppWidgetId());
                            }

                            activity.removeOnActivityResultListener(CONFIGURATION_CODE);
                        });

                if (!result) {
                    requireWidgetHost().deleteAppWidgetId(host.getAppWidgetId());
                    activity.removeOnActivityResultListener(CONFIGURATION_CODE);
                } else {
                    requireWidgetHost().startAppWidgetConfigureActivityForResult(activity, identifier,
                            Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                            CONFIGURATION_CODE, getActivityOptionsBundle());
                }
            } catch (ActivityNotFoundException exception) {
                completeWidgetSetup(widget, host);
                activity.removeOnActivityResultListener(CONFIGURATION_CODE);

                Log.w(TAG, "No configure activity found for identifier " + identifier);
            }
        }
    }

    private void completeWidgetSetup(Widget widget, AppWidgetHostView host) {
        widgetStore.edit()
                .putString(String.valueOf(widget.id), widget.serialize())
                .apply();

        grid.attach(host, widget);

        // Widgets can only be added while unlocked, drop any stale state
        setLocked(false);
        updatePlaceholderVisibility(View.GONE);
    }

    private AppWidgetHostView createWidgetView(AppWidgetManager manager, Widget widget) {
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(widget.id);
        AppWidgetHostView host = requireWidgetHost()
                .createView(activity.getApplicationContext(), widget.id, info);

        host.setOnLongClickListener(v -> {
            if (isLocked()) {
                return false;
            }

            Vibrations.getInstance().vibrate();

            PopupMenu menu = new PopupMenu(activity);
            Resources resources = getResources();

            menu.add(new PopupMenu.Item(resources.getString(R.string.remove),
                    AppCompatResources.getDrawable(activity, R.drawable.ic_delete),
                    view -> deleteWidget(host))
            );

            menu.add(new PopupMenu.Item(resources.getString(R.string.create_a_widget),
                    AppCompatResources.getDrawable(activity, R.drawable.ic_add),
                    view -> showWidgetPicker())
            );

            if (info.configure != null) {
                menu.add(new PopupMenu.Item(resources.getString(R.string.configure_widget),
                        AppCompatResources.getDrawable(activity, R.drawable.ic_edit),
                        view -> {
                            if (activity.addOnActivityResultListener(CONFIGURATION_CODE,
                                    (resultCode, intent) -> {
                                        host.forceLayout();
                                        activity.removeOnActivityResultListener(CONFIGURATION_CODE);
                                    })) {
                                requireWidgetHost()
                                        .startAppWidgetConfigureActivityForResult(activity, widget.id,
                                                Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS
                                                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                                                CONFIGURATION_CODE, getActivityOptionsBundle());
                            }
                        })
                );
            }

            if (widget.size == WidgetSize.SMALL) {
                menu.add(new PopupMenu.Item(resources.getString(R.string.move_left),
                        AppCompatResources.getDrawable(activity, R.drawable.ic_move_left),
                        view -> moveWidgetLeftRight(widget, +1)));

                menu.add(new PopupMenu.Item(resources.getString(R.string.move_right),
                        AppCompatResources.getDrawable(activity, R.drawable.ic_move_right),
                        view -> moveWidgetLeftRight(widget, -1)));
            }

            menu.add(new PopupMenu.Item(resources.getString(R.string.move_up),
                    AppCompatResources.getDrawable(activity, R.drawable.ic_move_up),
                    view -> moveWidgetUpDown(widget, +1)));

            menu.add(new PopupMenu.Item(resources.getString(R.string.move_down),
                    AppCompatResources.getDrawable(activity, R.drawable.ic_move_down),
                    view -> moveWidgetUpDown(widget, -1)));

            menu.setOnDismissListener(() -> host.animate().scaleY(1)
                    .scaleX(1)
                    .alpha(1)
                    .setDuration(Animation.SHORT.getDuration()));

            menu.show(activity, host, PopupMenu.PIVOT_CENTER_HORIZONTAL, true);

            return true;
        });

        return host;
    }

    private void moveWidgetLeftRight(Widget widget, int direction) {
        if (widget.size != WidgetSize.SMALL) return;

        List<WidgetContainer> list = new ArrayList<>();
        for (int i = 0; i < grid.getChildCount(); i++) {
            list.add((WidgetContainer) grid.getChildAt(i));
        }
        list.sort(Comparator.comparingInt(WidgetContainer::getPosition));

        int targetIndex = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getWidget().id == widget.id) {
                targetIndex = i;
                break;
            }
        }
        if (targetIndex == -1) return;

        WidgetContainer wc = list.get(targetIndex);
        int swapIndex = targetIndex + direction;

        if (swapIndex >= 0 && swapIndex < list.size()) {
            WidgetContainer swapWc = list.get(swapIndex);
            if (swapWc.getSize() == WidgetSize.SMALL && swapWc.getOriginRow() == wc.getOriginRow()) {
                Widget swapWidget = swapWc.getWidget();
                int tempPos = widget.position;
                widget.position = swapWidget.position;
                swapWidget.position = tempPos;

                widgetStore.edit()
                        .putString(String.valueOf(widget.id), widget.serialize())
                        .putString(String.valueOf(swapWidget.id), swapWidget.serialize())
                        .apply();

                grid.reorder();
            }
        }
    }

    private void moveWidgetUpDown(Widget widget, int direction) {
        List<WidgetContainer> list = new ArrayList<>();
        for (int i = 0; i < grid.getChildCount(); i++) {
            list.add((WidgetContainer) grid.getChildAt(i));
        }
        list.sort(Comparator.comparingInt(WidgetContainer::getPosition));

        int targetIndex = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getWidget().id == widget.id) {
                targetIndex = i;
                break;
            }
        }
        if (targetIndex == -1) return;

        int chunkStart = targetIndex;
        int chunkEnd = targetIndex;

        WidgetContainer wc = list.get(targetIndex);
        if (wc.getSize() == WidgetSize.SMALL) {
            int row = wc.getOriginRow();
            while (chunkStart > 0) {
                WidgetContainer prev = list.get(chunkStart - 1);
                if (prev.getSize() == WidgetSize.SMALL && prev.getOriginRow() == row) {
                    chunkStart--;
                } else {
                    break;
                }
            }
            while (chunkEnd < list.size() - 1) {
                WidgetContainer next = list.get(chunkEnd + 1);
                if (next.getSize() == WidgetSize.SMALL && next.getOriginRow() == row) {
                    chunkEnd++;
                } else {
                    break;
                }
            }
        }

        int swapStart = -1;
        int swapEnd = -1;

        if (direction == -1) { // UP
            if (chunkStart == 0) return;
            swapEnd = chunkStart - 1;
            swapStart = swapEnd;
            WidgetContainer prevWc = list.get(swapEnd);
            if (prevWc.getSize() == WidgetSize.SMALL) {
                int row = prevWc.getOriginRow();
                while (swapStart > 0) {
                    WidgetContainer p = list.get(swapStart - 1);
                    if (p.getSize() == WidgetSize.SMALL && p.getOriginRow() == row) {
                        swapStart--;
                    } else {
                        break;
                    }
                }
            }
        } else { // DOWN
            if (chunkEnd == list.size() - 1) return;
            swapStart = chunkEnd + 1;
            swapEnd = swapStart;
            WidgetContainer nextWc = list.get(swapStart);
            if (nextWc.getSize() == WidgetSize.SMALL) {
                int row = nextWc.getOriginRow();
                while (swapEnd < list.size() - 1) {
                    WidgetContainer n = list.get(swapEnd + 1);
                    if (n.getSize() == WidgetSize.SMALL && n.getOriginRow() == row) {
                        swapEnd++;
                    } else {
                        break;
                    }
                }
            }
        }

        int rangeStart = Math.min(chunkStart, swapStart);
        int rangeEnd = Math.max(chunkEnd, swapEnd);

        List<Integer> positions = new ArrayList<>();
        for (int i = rangeStart; i <= rangeEnd; i++) {
            positions.add(list.get(i).getPosition());
        }

        List<WidgetContainer> newOrder = new ArrayList<>();
        if (direction == -1) {
            for (int i = chunkStart; i <= chunkEnd; i++) newOrder.add(list.get(i));
            for (int i = swapStart; i <= swapEnd; i++) newOrder.add(list.get(i));
        } else {
            for (int i = swapStart; i <= swapEnd; i++) newOrder.add(list.get(i));
            for (int i = chunkStart; i <= chunkEnd; i++) newOrder.add(list.get(i));
        }

        SharedPreferences.Editor editor = widgetStore.edit();
        for (int i = 0; i < newOrder.size(); i++) {
            Widget w = newOrder.get(i).getWidget();
            w.position = positions.get(i);
            editor.putString(String.valueOf(w.id), w.serialize());
        }
        editor.apply();

        grid.reorder();
    }

    private void deleteWidget(AppWidgetHostView host) {
        String identifier = String.valueOf(host.getAppWidgetId());

        if (widgetStore.contains(identifier)) {
            Widget holder =
                    Widget.deserialize(
                            widgetStore.getString(identifier, null));

            if (holder != null) {
                widgetStore.edit()
                        .remove(identifier)
                        .apply();
            }
        }

        requireWidgetHost().deleteAppWidgetId(host.getAppWidgetId());
        grid.removeView((View) (host.getParent()));

        updatePlaceholderVisibility(grid.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    public @NonNull WidgetHost requireWidgetHost() {
        if (host == null) {
            host = new WidgetHost(activity, HOST_ID);

            host.startListening();
        }

        return host;
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        updatePlaceholderVisibility(placeholder.getVisibility());
    }

    @Override
    public void onStart() {
        super.onStart();

        if (host != null) {
            host.startListening();
        }
    }

    @Override
    public void onStop() {
        scroller.scrollTo(0, 0);
        cancelUnlock();

        if (host != null) {
            try {
                host.stopListening();
            } catch (Exception exception) {
                Log.e(TAG, "onStop: " + exception.getMessage());
            }
        }

        super.onStop();
    }

    private static Bundle getActivityOptionsBundle() {
        ActivityOptions activityOptions = ActivityOptions.makeBasic();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            activityOptions.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activityOptions.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
        }

        return activityOptions.toBundle();
    }
}
