package com.fongmi.android.tv.ui.adapter;
import com.fongmi.android.tv.utils.ToastUtil;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.loader.BaseLoader;
import com.fongmi.android.tv.bean.Plugin;
import com.fongmi.android.tv.bean.PluginHealth;
import com.fongmi.android.tv.bean.PluginKinds;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.utils.ShortDramaHelper;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class PluginAdapter extends RecyclerView.Adapter<PluginAdapter.ViewHolder> {
    private final List<Plugin> plugins;
    private final Runnable onChanged;

    public PluginAdapter(List<Plugin> plugins, Runnable onChanged) {
        this.plugins = plugins;
        this.onChanged = onChanged;
    }

    /** 素白管理模式（B 稿 04：长按条目进入）：行上露勾选框、开关与删除字隐藏。磨砂永不进入（恒 false、行形照旧）。 */
    private boolean manageMode;
    /** 长按进管理模式的回调（素白支专用，由 PluginActivity 接）。 */
    private Runnable onManageRequest;

    public void setOnManageRequest(Runnable r) {
        onManageRequest = r;
    }

    public void setManageMode(boolean manage) {
        if (manageMode == manage) return;
        manageMode = manage;
        if (!manage) for (Plugin p : plugins) p.setSelected(false);
        notifyDataSetChanged();
    }

    public boolean isManageMode() {
        return manageMode;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 双布局按态选（照 HistoryAdapter 先例）：素白＝现行 item_plugin（平铺行）；
        // 磨砂＝item_plugin_old（改前逐字）。两布局 id/类型逐个全等。
        View v = LayoutInflater.from(parent.getContext()).inflate(com.xingchen.tv.theme.SkinSwap.isSubai() ? R.layout.item_plugin : R.layout.item_plugin_old, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Plugin p = plugins.get(position);
        boolean subai = com.xingchen.tv.theme.SkinSwap.isSubai();
        if (subai) {
            // 素白行形随管理模式翻：勾选框只在管理模式出，开关/删除字在管理模式藏（稿 04 管理模式注）
            holder.cbSelect.setVisibility(manageMode ? View.VISIBLE : View.GONE);
            holder.switchEnable.setVisibility(manageMode ? View.GONE : View.VISIBLE);
            holder.tvDelete.setVisibility(manageMode ? View.GONE : View.VISIBLE);
            // 长按进管理模式（稿 04）；短剧标的切换保留在标本身的点击上（下方既有接线不动）
            holder.itemView.setOnLongClickListener(v -> {
                if (onManageRequest != null) onManageRequest.run();
                return true;
            });
        }
        holder.tvName.setText(p.getName());
        holder.tvVersion.setText(p.isEnabled() ? "已启用" : "已停用");
        bindHealth(holder, p);
        holder.cbSelect.setOnCheckedChangeListener(null);
        holder.cbSelect.setChecked(p.isSelected());
        holder.switchEnable.setOnCheckedChangeListener(null);
        holder.switchEnable.setChecked(p.isEnabled());
        
        // 短剧标记：行内「短剧」小标是可见入口（点它切换），长按整行保留为备用入口。
        // HTML 源不带此标（短剧标记是 PY/JS 蜘蛛源的概念，ShortDramaHelper 同口径）：
        // 只隐不删位——INVISIBLE 保住行高与开关/删除钮的位置，右上留白；
        // 点击/长按两个切换口一并摘除，防看不见的标记被误改。
        String fileName = new File(p.getPath() == null ? "" : p.getPath()).getName();
        if (PluginKinds.HTML.equals(p.getType())) {
            // 素白：短剧标 GONE（不占位）；磨砂维持 INVISIBLE 占位基线
            holder.tvShortDrama.setVisibility(subai ? View.GONE : View.INVISIBLE);
            holder.tvShortDrama.setOnClickListener(null);
            if (!subai) holder.itemView.setOnLongClickListener(null);
        } else {
            holder.tvShortDrama.setVisibility(View.VISIBLE);
            updateShortDramaBadge(holder.tvShortDrama, fileName);
            holder.tvShortDrama.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= plugins.size()) return;
                String fn = new File(plugins.get(pos).getPath() == null ? "" : plugins.get(pos).getPath()).getName();
                boolean next = !ShortDramaHelper.isPluginShortDrama(fn);
                ShortDramaHelper.setPluginShortDrama(fn, next);
                updateShortDramaBadge(holder.tvShortDrama, fn);
                ToastUtil.show(v.getContext(), next ? "已标记为短剧源" : "已取消短剧标记", Toast.LENGTH_SHORT);
            });
            if (!subai) holder.itemView.setOnLongClickListener(v -> {
                boolean next = !ShortDramaHelper.isPluginShortDrama(fileName);
                ShortDramaHelper.setPluginShortDrama(fileName, next);
                updateShortDramaBadge(holder.tvShortDrama, fileName);
                ToastUtil.show(v.getContext(), next ? "已标记为短剧源" : "已取消短剧标记", Toast.LENGTH_SHORT);
                return true;
            });
        }

        holder.cbSelect.setOnCheckedChangeListener((btn, checked) -> {
            p.setSelected(checked);
        });
        
        holder.switchEnable.setOnCheckedChangeListener((btn, checked) -> {
            p.setEnabled(checked);
            holder.tvVersion.setText(checked ? "已启用" : "已停用");
        });
        
        holder.tvDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || pos >= plugins.size()) return;
            // 素白照 B 稿 04 弹窗组：单条删除先出居中确认框，确认才删；磨砂维持即时删除基线。
            // 皮判定在点击这一刻现取（W5 项19）：不许用 onBindViewHolder 绑定时捕获的 subai——
            // 列表绑完后切皮、页面不重绑时，旧捕获值会让删除走错皮的框/行为。
            if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
                showDeleteConfirm(v, plugins.get(pos));
                return;
            }
            deleteAt(holder);
        });
    }

    /** 单条删除确认框（素白专用）：dialog_plugin_delete_confirm，文案照稿「确定删除「名」吗？删除后该源不再可用。」；居中、宽写死 320dp。 */
    private void showDeleteConfirm(View view, Plugin item) {
        android.content.Context context = view.getContext();
        if (!(context instanceof androidx.fragment.app.FragmentActivity)) return;
        androidx.fragment.app.FragmentActivity activity = (androidx.fragment.app.FragmentActivity) context;
        if (activity.isFinishing()) return;
        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_plugin_delete_confirm, null);
        com.xingchen.tv.theme.SkinSwap.dialogFrame(dialogView);
        TextView tvMessage = dialogView.findViewById(R.id.tv_message);
        if (tvMessage != null) tvMessage.setText("确定删除「" + item.getName() + "」吗？删除后该源不再可用。");
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(activity).setView(dialogView).create();
        dialogView.findViewById(R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btn_delete).setOnClickListener(v -> {
            dialog.dismiss();
            int pos = plugins.indexOf(item);
            if (pos >= 0) performDelete(item, pos);
        });
        // 摆位在 show 之前落定（全应用居中框口径：宽 320dp 写死、居中）
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            android.view.WindowManager.LayoutParams params = window.getAttributes();
            params.gravity = android.view.Gravity.CENTER;
            params.width = (int) (320 * activity.getResources().getDisplayMetrics().density);
            params.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }
        dialog.show();
    }

    /** 磨砂即时删除入口：按 Holder 当前位置删（基线行为原样）。 */
    private void deleteAt(ViewHolder holder) {
        int pos = holder.getBindingAdapterPosition();
        if (pos == RecyclerView.NO_POSITION || pos >= plugins.size()) return;
        performDelete(plugins.get(pos), pos);
    }

    /** 单条删除本体（两皮共用，行为与基线一字不差）：删文件＋摘行＋按类型失效＋首页重载。 */
    private void performDelete(Plugin item, int pos) {
        String itemPath = item.getPath();
        boolean py = itemPath != null && itemPath.endsWith(".py");
        boolean js = itemPath != null && (itemPath.endsWith(".js") || itemPath.endsWith(".wv"));
        if (itemPath != null) new File(itemPath).delete();
        plugins.remove(pos);
        notifyItemRemoved(pos);
        // 单删也要走失效：只清该插件对应的蜘蛛＋首页缓存并让首页立刻重载，
        // 否则首页还挂着已删插件的旧内容；旧写法是单删一个就全清全部 py 蜘蛛。
        // html 无蜘蛛：不进这两支（旧二分会把删 html 误当 js 全清），靠下面的
        // RefreshEvent.home 让各枚举面按新目录状态摘掉该源。
        try {
            if (py) BaseLoader.get().invalidatePyScript(itemPath);
            else if (js) BaseLoader.get().clearJs();
        } catch (Throwable ignored) {
            android.util.Log.e("PluginAdapter", "PluginAdapter.delete invalidate failed", ignored);
        }
        RefreshEvent.home();
        if (onChanged != null) onChanged.run();
    }

    private void updateShortDramaBadge(TextView badge, String fileName) {
        boolean marked = ShortDramaHelper.isPluginShortDrama(fileName);
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 素白照稿：短剧标带标识才出（未标 GONE），字色恒深金 #B8862E（衬底在素白行布局）
            badge.setTextColor(0xFFB8862E);
            badge.setVisibility(marked ? View.VISIBLE : View.GONE);
            return;
        }
        badge.setTextColor(marked ? 0xFFF0A400 : 0xFF8A8F98);
    }

    @Override
    public int getItemCount() {
        return plugins.size();
    }

    public void selectAll(boolean checked) {
        for (Plugin p : plugins) p.setSelected(checked);
        notifyDataSetChanged();
    }

    public List<Plugin> getSelected() {
        List<Plugin> result = new ArrayList<>();
        for (Plugin p : plugins) if (p.isSelected()) result.add(p);
        return result;
    }

    /** 健康检测结果：插件名下直接出档位（持久化的上次结果；检测中由 Activity 标记）。 */
    private void bindHealth(ViewHolder holder, Plugin p) {
        android.content.Context c = holder.itemView.getContext();
        int grade;
        long ms = 0;
        String reason = "";
        if (testingPaths.contains(p.getPath())) {
            grade = PluginHealth.TESTING;
        } else {
            PluginHealth.Result r = PluginHealth.get(c, p.getPath());
            grade = r.grade;
            ms = r.ms;
            reason = r.reason;
        }
        if (com.xingchen.tv.theme.SkinSwap.isSubai()) {
            // 素白照 B 稿 04：健康列恒出（含未检测）——正常（绿 #3D8B4F）／慢（深金 #B8862E，带耗时）／
            // 失效（红 #C0392B）／未检测·检测中（#8B8E94）；文案用稿面词，不用磨砂侧的能用/挂了
            holder.tvHealth.setVisibility(View.VISIBLE);
            switch (grade) {
                case PluginHealth.OK:
                    holder.tvHealth.setText("正常");
                    holder.tvHealth.setTextColor(0xFF3D8B4F);
                    break;
                case PluginHealth.SLOW:
                    holder.tvHealth.setText("慢 · " + String.format(java.util.Locale.US, "%.1fs", ms / 1000f));
                    holder.tvHealth.setTextColor(0xFFB8862E);
                    break;
                case PluginHealth.DEAD:
                    holder.tvHealth.setText("失效");
                    holder.tvHealth.setTextColor(0xFFC0392B);
                    break;
                case PluginHealth.TESTING:
                    holder.tvHealth.setText("检测中…");
                    holder.tvHealth.setTextColor(0xFF8B8E94);
                    break;
                default:
                    holder.tvHealth.setText("未检测");
                    holder.tvHealth.setTextColor(0xFF8B8E94);
                    break;
            }
            return;
        }
        if (grade == PluginHealth.UNKNOWN) {
            holder.tvHealth.setVisibility(View.GONE);
            return;
        }
        holder.tvHealth.setVisibility(View.VISIBLE);
        String label = PluginHealth.label(grade);
        if (grade == PluginHealth.OK || grade == PluginHealth.SLOW) {
            label += " · " + String.format(java.util.Locale.US, "%.1fs", ms / 1000f);
        } else if (grade == PluginHealth.DEAD && !reason.isEmpty()) {
            label += " · " + reason;
        }
        holder.tvHealth.setText(label);
        holder.tvHealth.setTextColor(PluginHealth.color(grade));
    }

    /** 检测中集合（Activity 维护，Adapter 只读）。 */
    private final java.util.Set<String> testingPaths = new java.util.HashSet<>();

    public void setTesting(java.util.Set<String> paths) {
        testingPaths.clear();
        if (paths != null) testingPaths.addAll(paths);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        CheckBox cbSelect;
        TextView tvName, tvVersion, tvDelete, tvShortDrama, tvHealth;
        Switch switchEnable;
        ViewHolder(View itemView) {
            super(itemView);
            cbSelect = itemView.findViewById(R.id.cb_select);
            tvName = itemView.findViewById(R.id.tv_name);
            tvVersion = itemView.findViewById(R.id.tv_version);
            tvDelete = itemView.findViewById(R.id.tv_delete);
            tvShortDrama = itemView.findViewById(R.id.tv_short_drama);
            tvHealth = itemView.findViewById(R.id.tv_health);
            switchEnable = itemView.findViewById(R.id.switch_enable);
        }
    }
}