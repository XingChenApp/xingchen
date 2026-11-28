package com.fongmi.android.tv.api.hk;

import java.util.List;

/**
 * 条目 extra 解析豆子：8.83 com.example.hikerview.ui.home.model.article.extra.BaseExtra
 * 同形（字段/读写方法逐个对齐官包 smali）。HkItem.getBaseExtra() 把 extra 原始
 * JSON 串解析成本类给规则 JS 直调用（如 hikerPop 读 item.getBaseExtra().getId()）。
 * 本类在 proguard 保名名单内（方法名是 JS 契约，不能被 R8 改名）。
 */
public class HkBaseExtra {

    private String cls;
    private boolean delegateOnlySearch;
    private String id;
    private boolean inheritTitle;
    private List<Object> longClick;
    private boolean newWindow;
    private String pageTitle;
    private String rules;
    private String windowId;

    public HkBaseExtra() {
    }

    public String getCls() {
        return cls;
    }

    public void setCls(String cls) {
        this.cls = cls;
    }

    public boolean isDelegateOnlySearch() {
        return delegateOnlySearch;
    }

    public void setDelegateOnlySearch(boolean delegateOnlySearch) {
        this.delegateOnlySearch = delegateOnlySearch;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public boolean isInheritTitle() {
        return inheritTitle;
    }

    public void setInheritTitle(boolean inheritTitle) {
        this.inheritTitle = inheritTitle;
    }

    public List<Object> getLongClick() {
        return longClick;
    }

    public void setLongClick(List<Object> longClick) {
        this.longClick = longClick;
    }

    public boolean isNewWindow() {
        return newWindow;
    }

    public void setNewWindow(boolean newWindow) {
        this.newWindow = newWindow;
    }

    public String getPageTitle() {
        return pageTitle;
    }

    public void setPageTitle(String pageTitle) {
        this.pageTitle = pageTitle;
    }

    public String getRules() {
        return rules;
    }

    public void setRules(String rules) {
        this.rules = rules;
    }

    public String getWindowId() {
        return windowId;
    }

    public void setWindowId(String windowId) {
        this.windowId = windowId;
    }
}
