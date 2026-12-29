import org.gradle.api.tasks.testing.Test

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("app.cash.paparazzi")
    // T106：detekt 静态检查（版本随根项目 1.23.8）
    id("io.gitlab.arturbosch.detekt")
}

base {
    archivesName = "sofatype"
}

// T105：发布签名经环境变量注入（CI 由 GitHub Secrets 还原 keystore 后传入；keystore 本体不入库）。
// 四个变量须同时在场或同时缺席：部分在场直接失败，防止半配置状态下静默产出 unsigned 发布包。
val ciStoreFile = System.getenv("SOFATYPE_RELEASE_STORE_FILE")
val ciStorePassword = System.getenv("SOFATYPE_RELEASE_STORE_PASSWORD")
val ciKeyAlias = System.getenv("SOFATYPE_RELEASE_KEY_ALIAS")
val ciKeyPassword = System.getenv("SOFATYPE_RELEASE_KEY_PASSWORD")
val ciSigningVars = listOf(ciStoreFile, ciStorePassword, ciKeyAlias, ciKeyPassword)
val hasCiSigning = ciSigningVars.all { !it.isNullOrBlank() }
if (ciSigningVars.any { !it.isNullOrBlank() } && !hasCiSigning) {
    throw GradleException(
        "发布签名环境变量部分缺失：SOFATYPE_RELEASE_STORE_FILE / STORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD 须同时提供",
    )
}

// T115：影视热词拉取间隔（小时）；-PsofatypeHotwordIntervalHours=<n> 构建期覆盖，缺省 12，非法值构建失败
val hotwordIntervalHours = findProperty("sofatypeHotwordIntervalHours")?.let { raw ->
    raw.toString().toIntOrNull() ?: throw GradleException("sofatypeHotwordIntervalHours 非整数：$raw")
} ?: 12

android {
    namespace = "com.sofatype.ime"
    compileSdk = 34 // 对齐 nix SDK 内 platform android-34

    defaultConfig {
        applicationId = "com.sofatype.ime"
        // PRD 第 12 章决策 13：Android TV 6.0+；验收机小米电视4（MiTV4-ANSM0）为 Android 6.0.1
        minSdk = 23
        targetSdk = 34
        // PRD 第 12 章决策 19：版本随发布批次递增，首版基线 0.1.0(1)，当前 0.3.1(10)
        versionCode = 10
        versionName = "0.3.1"
        // T115：影视热词外部源拉取间隔（小时），默认 12，构建期可用 -PsofatypeHotwordIntervalHours=<n> 覆盖
        buildConfigField("int", "HOTWORD_FETCH_INTERVAL_HOURS", "$hotwordIntervalHours")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasCiSigning) {
            create("ciRelease") {
                storeFile = file(ciStoreFile!!)
                storePassword = ciStorePassword
                keyAlias = ciKeyAlias
                keyPassword = ciKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // 首版不做混淆与裁剪，缩小构建变量面；后续版本需要时再评估
            isMinifyEnabled = false
            // T105：有签名环境（CI / 本地显式注入）即产签名包，产物名 sofatype-release.apk；
            // 无签名环境维持 unsigned 产物 sofatype-release-unsigned.apk（本地装机 jarsigner 路径不受影响）
            if (hasCiSigning) {
                signingConfig = signingConfigs.getByName("ciRelease")
            }
        }
    }

    buildFeatures {
        // T2（PRD 决策 21）：测试输入区以 BuildConfig.DEBUG 门控，需生成 BuildConfig 类
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        // T9（PRD 决策 28）：拼音词库 SPD1 转换产物入包 —— pinyin 模块的
        // assets/dict/pinyin_dict.bin 以 APK assets 形式内置（原始源文件不入库）。
        // T85（方向 C）：同目录高频子集产物 pinyin_dict_highfreq.bin 一并入包。
        getByName("main") {
            assets.srcDir(rootDir.resolve("pinyin/assets"))
        }
    }
}

// T109（KGP 2.3）：kotlinOptions DSL 移除，jvmTarget 迁 compilerOptions（与 pinyin 模块同形）
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// T10 接线补依赖边：app 依赖 :pinyin 后，:pinyin 任务与 app 任务进入同一构建图，
// merge{Debug,Release}Assets 消费 pinyin/assets（convertDict 的输出目录）必须显式声明依赖，
// 否则 Gradle 隐式依赖校验直接失败（T32：release 变体此前漏配，assembleRelease 报错）；
// 先过 sha256 门禁与转换，再合并 assets。
// 变体任务由 AGP 后注册，用惰性匹配挂依赖；debug / release 两变体共用 assets 源目录，边都要挂。
tasks.matching { it.name == "mergeDebugAssets" || it.name == "mergeReleaseAssets" }.configureEach {
    dependsOn(":pinyin:buildDict")
    dependsOn(":pinyin:buildHotDict")
}

tasks.withType<Test>().configureEach {
    if (name != "doubanRealTest") {
        filter {
            excludeTestsMatching("com.sofatype.ime.hotword.DoubanRealFetchTest")
        }
    }
}

afterEvaluate {
    val unitTest = tasks.named<Test>("testDebugUnitTest")
    tasks.register<Test>("doubanRealTest") {
        group = "verification"
        description = "真实豆瓣接口 JVM 核验（需联网；默认单测不运行）"
        testClassesDirs = unitTest.get().testClassesDirs
        classpath = unitTest.get().classpath
        useJUnit()
        filter {
            includeTestsMatching("com.sofatype.ime.hotword.DoubanRealFetchTest")
            isFailOnNoMatchingTests = true
        }
    }
}

// T106：baseline 入库（首跑生成），存量放行、新增必拦
// T107（拍板 1）：detekt config 增量禁用 MagicNumber，其余沿用默认配置
detekt {
    baseline = file("config/detekt/baseline.xml")
    buildUponDefaultConfig = true
    config.setFrom(files(rootDir.resolve("config/detekt/detekt.yml")))
}

dependencies {
    // T3：占位键盘纯逻辑单元测试（仅 test 作用域，不进产品依赖，AGENTS.md 禁止事项 1）
    testImplementation("junit:junit:4.13.2")
    // T10：拼音引擎接线（FR-A8）——:pinyin 为本仓库自有纯 Kotlin JVM 模块（决策 28，无第三方依赖）
    implementation(project(":pinyin"))
    // T14（FR-B4）：二维码生成用 ZXing core（工具链拍板 2026-11-03「二维码 ZXing core」；
    // 仅 core 纯 Java 库，无 ZXing Android 嵌入件等第三方 SDK）
    implementation("com.google.zxing:core:3.5.3")
    // T71 · 决策 60：日志组件 Timber（户主明确指令，「纯 Kotlin 无第三方 SDK」约束的指令例外，
    // 随 ZXing 先例入册；issue T71 如实记录）——双树 = logcat 树（行为同现状）+ 文件树（开关控制）。
    implementation("com.jakewharton.timber:timber:5.0.1")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
    // T106：detekt formatting 规则集（仅 detekt 分析进程使用，不进产品依赖）
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:1.23.8")
}
