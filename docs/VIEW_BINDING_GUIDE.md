# Android ViewBinding 启用与实战

本文从零介绍 Android ViewBinding，并结合本仓库的 Java、XML 和 Gradle convention plugin 说明实际用法。适用于 Activity、Fragment 和 RecyclerView。

## 1. ViewBinding 是什么

ViewBinding 会为每个 XML 布局生成一个绑定类。绑定类提供对布局中有 ID 的 View 的强类型引用，因此通常不需要手写 `findViewById`。

例如，`res/layout/activity_main.xml` 中有：

```xml
<TextView
    android:id="@+id/tv_clock"
    android:layout_width="match_parent"
    android:layout_height="wrap_content" />
```

开启 ViewBinding 后，可通过 `ActivityMainBinding` 访问它：

```java
binding.tvClock.setText("北京时间");
```

ViewBinding 只负责把布局中的 View 暴露给代码，不负责数据绑定、表达式求值或观察数据变化。它不要求把布局根节点改成 `<layout>`，也不要求额外添加运行时依赖。

## 2. 启用 ViewBinding

### 2.1 Android Application

在普通 Android Gradle Plugin 项目中，可在模块的 `build.gradle` 中启用：

```groovy
android {
    buildFeatures {
        viewBinding = true
    }
}
```

本仓库已通过 convention plugin 统一启用，应用模块无需重复配置：

- `finace.android.application` 在 `AndroidApplicationConventionPlugin` 中设置 `viewBinding`。
- `finace.android.feature` 自动应用 `finace.android.library.viewbinding`。
- 普通 Android library 可使用 `libs.plugins.finace.android.library.viewbinding`。

例如，本仓库的 `core/ui/build.gradle` 使用：

```groovy
plugins {
    alias(libs.plugins.finace.android.library.viewbinding)
}
```

Feature 模块使用 `finace.android.feature` 时，ViewBinding 已由插件启用。纯 JVM 模块（例如 `core:common`）没有 Android 布局，不需要开启它。

### 2.2 生成类名与字段名

绑定类根据布局文件名生成，去掉下划线并使用 PascalCase：

| 布局文件 | 生成的绑定类 |
|---|---|
| `activity_main.xml` | `ActivityMainBinding` |
| `fragment_fund_detail.xml` | `FragmentFundDetailBinding` |
| `item_fund_row.xml` | `ItemFundRowBinding` |

View 字段根据 `android:id` 生成 camelCase 名称：

| XML ID | Java 字段 |
|---|---|
| `@+id/tv_clock` | `tvClock` |
| `@+id/refresh_layout` | `refreshLayout` |
| `@+id/list_fund_main` | `listFundMain` |

类位于模块 `namespace` 对应的 `databinding` 包中。比如应用 namespace 为 `com.finaceplay.android` 时，`ActivityMainBinding` 的完整包名是 `com.finaceplay.android.databinding`。

## 3. Activity：从布局到可交互页面

### 第一步：在 XML 中声明 ID

```xml
<!-- res/layout/activity_example.xml -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical">

    <TextView
        android:id="@+id/tv_title"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:text="标题" />

    <Button
        android:id="@+id/btn_refresh"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="刷新" />
</LinearLayout>
```

只有有 ID 的 View 才会成为绑定字段。根布局通过 `getRoot()` 访问。

### 第二步：在 Activity 中 inflate

```java
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.app.databinding.ActivityExampleBinding;

public final class ExampleActivity extends AppCompatActivity {
    private ActivityExampleBinding binding;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityExampleBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.tvTitle.setText("ViewBinding 页面");
        binding.btnRefresh.setOnClickListener(view -> refresh());
    }

    private void refresh() {
        binding.tvTitle.setText("已刷新");
    }
}
```

常见流程就是：`Binding.inflate(...)`、`setContentView(binding.getRoot())`，然后通过 `binding.<字段>` 读取或更新 View。

### 本仓库中的实际写法

本仓库的 `MainActivity` 使用 `ActivityMainBinding`：

```java
binding = ActivityMainBinding.inflate(getLayoutInflater());
setContentView(binding.getRoot());
startClock(binding.tvClock);
binding.navFund.setOnClickListener(
    view -> Router.openEntry(this, Router.ACT_FUND, EntryParam.of("bottom_nav"))
);
```

Feature 页面使用方式相同。例如 `FundActivity` 通过 `ActivityFundBinding` 访问搜索框、列表、刷新布局和状态视图。Binding 负责 View 引用，页面状态仍由 Activity/ViewModel 管理。

## 4. Fragment：注意 View 生命周期

Fragment 的生命周期长于它的 View。ViewBinding 应在 `onCreateView` 创建，并在 `onDestroyView` 清空，避免 Fragment 在 View 销毁后继续持有旧布局。

```java
public final class ExampleFragment extends Fragment {
    private FragmentExampleBinding binding;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentExampleBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnRefresh.setOnClickListener(v -> refresh());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private void refresh() {
        FragmentExampleBinding current = binding;
        if (current != null) {
            current.tvStatus.setText("已刷新");
        }
    }
}
```

Fragment 的布局使用 `inflate(inflater, container, false)`，不要传 `true`：FragmentManager 会负责把返回的根 View 放入容器。

## 5. RecyclerView：ViewHolder 持有行绑定

列表行布局 `item_fund_row.xml` 会生成 `ItemFundRowBinding`。在 `onCreateViewHolder` 中 inflate 一次，并让 ViewHolder 保存绑定对象：

```java
static final class FundHolder extends RecyclerView.ViewHolder {
    final ItemFundRowBinding binding;

    FundHolder(ItemFundRowBinding binding) {
        super(binding.getRoot());
        this.binding = binding;
    }
}

@NonNull
@Override
public FundHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    ItemFundRowBinding binding = ItemFundRowBinding.inflate(
        LayoutInflater.from(parent.getContext()), parent, false);
    return new FundHolder(binding);
}

@Override
public void onBindViewHolder(@NonNull FundHolder holder, int position) {
    Fund item = items.get(position);
    holder.binding.tvFundName.setText(item.name);
    holder.binding.getRoot().setOnClickListener(v -> listener.onClick(item));
}
```

`parent` 必须传给 inflate，以便布局参数按 RecyclerView 容器正确生成；第三个参数传 `false`，由 RecyclerView 添加行 View。

## 6. 资源变体、include 与空安全

- 如果 `layout/`、`layout-land/` 等资源变体中存在同一布局文件，尽量保持 View ID 一致。某个 ID 只存在于部分变体时，生成字段可能为 nullable，访问前应判空。
- 同一 ID 在不同布局变体中应保持相同语义和兼容的 View 类型，避免生成类型不明确或运行时行为不一致。
- 对 `<include>` 布局，给 include 节点设置稳定 ID，并检查生成的字段类型。不要假设父 Binding 会把被包含布局内的所有控件都直接暴露出来；复杂子布局可封装为自定义 View，或按生成的 Binding API 访问。
- `ViewStub` 只有在 inflate 后才有实际内容。绑定类不会替代 ViewStub 的 inflate 流程。
- Binding 只持有布局 View 引用，不会自动处理异步回调。异步结果到达时仍要遵守 Activity/Fragment 生命周期。

## 7. ViewBinding 与 DataBinding 的区别

| 能力 | ViewBinding | DataBinding |
|---|---|---|
| 通过强类型字段访问 View | 支持 | 支持 |
| XML 中编写 `@{...}` 表达式 | 不支持 | 支持 |
| 生成数据绑定表达式和观察逻辑 | 不支持 | 支持 |
| 适合简单 View 引用 | 是 | 可以，但通常更重 |

本仓库采用 ViewBinding。不要为使用 ViewBinding 把 XML 根节点包进 `<layout>`，也不要在布局里写 `@{}`；业务状态观察、格式化和事件处理继续放在 Java 页面层或 ViewModel 中。

## 8. 常见问题排查

### 找不到 `ActivityExampleBinding`

1. 确认模块启用了 ViewBinding：应用使用 `finace.android.application`；Feature 使用 `finace.android.feature`；普通 Android library 使用 `finace.android.library.viewbinding`。
2. 确认布局在当前模块的 `src/main/res/layout/` 下，文件名符合命名规则。
3. 确认模块 namespace 与导入包一致。
4. 执行 Gradle Sync 或重新编译，检查资源 XML 错误。

### Binding 中找不到字段

- 检查目标 View 是否有 `android:id`。
- XML ID 中的下划线会转换为 Java 字段名的驼峰形式。
- 检查是否修改了另一个 layout variant，而当前构建使用的 variant 没有该 ID。

### 页面出现空指针或 View 泄漏

- Activity 确认已在访问字段前完成 inflate 和 `setContentView`。
- Fragment 仅在 View 创建后访问 Binding，并在 `onDestroyView` 中清空引用。
- 异步回调和延迟任务不要长期捕获已销毁的 Binding 或 View。

## 9. 构建验证

针对本仓库，可用以下命令验证绑定生成及页面编译：

```bash
# 编译应用与依赖模块
./gradlew :app:compileDebugJavaWithJavac

# 验证基金 Feature 的布局资源和 Binding
./gradlew :feature:fund:assembleDebug
```

新增 ViewBinding 页面时，先确认所属模块的 convention plugin 已启用 ViewBinding，再创建 XML、添加 ID、导入生成的 Binding 类并完成 inflate。保持布局绑定只负责 UI 引用，有助于页面逻辑、状态和资源生命周期清晰分离。
