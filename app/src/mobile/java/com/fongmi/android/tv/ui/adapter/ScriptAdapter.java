package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.fongmi.android.tv.R;
import java.io.File;
import java.util.List;

public class ScriptAdapter extends RecyclerView.Adapter<ScriptAdapter.ViewHolder> {
    private List<File> files;
    private File currentFile;
    private final OnItemClickListener listener;
    private OnItemLongClickListener longClickListener;

    public interface OnItemClickListener {
        void onItemClick(File file);
    }

    public interface OnItemLongClickListener {
        void onItemLongClick(File file);
    }

    public ScriptAdapter(List<File> files, OnItemClickListener listener) {
        this.files = files;
        this.listener = listener;
    }

    public void setOnItemLongClickListener(OnItemLongClickListener l) {
        this.longClickListener = l;
    }

    /** 当前在用脚本（与 SourceScriptsDialog.scrollToCurrent 同一口径：绝对路径比对），命中者为选中签。 */
    public void setCurrentFile(File file) {
        this.currentFile = file;
    }

    public void updateData(List<File> newFiles) {
        this.files = newFiles;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(com.xingchen.tv.theme.SkinSwap.isSubai() ? R.layout.item_script : R.layout.item_script_old, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        File f = files.get(position);
        holder.name.setText(f.getName());
        boolean selected = currentFile != null && currentFile.getAbsolutePath().equals(f.getAbsolutePath());
        holder.name.setSelected(selected);
        holder.name.setTypeface(com.xingchen.tv.theme.SkinSwap.isSubai() && selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(f);
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (longClickListener != null) {
                longClickListener.onItemLongClick(f);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return files.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView name;
        ViewHolder(View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.tv_script_name);
        }
    }
}
