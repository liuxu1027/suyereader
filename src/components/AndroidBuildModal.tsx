import { X, Smartphone, GitBranch, Volume2, FileCode2 } from 'lucide-react';

interface AndroidBuildModalProps {
  open: boolean;
  onClose: () => void;
}

export function AndroidBuildModal({ open, onClose }: AndroidBuildModalProps) {
  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="android-modal-title"
    >
      <div className="w-full max-w-2xl max-h-[88vh] overflow-y-auto rounded-2xl border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-xl p-6 sm:p-8">
        <div className="flex items-start justify-between gap-4 pb-4 border-b border-[var(--paper-border)]">
          <div>
            <p className="text-xs text-[var(--paper-subtle)]">
              原生工程 · GitHub Actions 自动出包
            </p>
            <h2 id="android-modal-title" className="text-xl font-editorial font-semibold mt-1">
              原生 Android 工程与 GitHub APK 构建指南
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl hover:bg-[var(--paper-surface)] transition-colors shrink-0"
            aria-label="关闭窗口"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="mt-5 space-y-5 text-sm leading-relaxed text-[var(--paper-muted)]">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="p-4 rounded-xl border border-[var(--paper-border)] bg-[var(--paper-surface)]/60">
              <div className="flex items-center gap-2 font-medium text-[var(--paper-ink)] mb-1.5">
                <Smartphone className="w-4 h-4 text-[var(--paper-accent)]" />
                原生技术栈（android/ 目录）
              </div>
              <p className="text-xs leading-relaxed">
                Kotlin + Jetpack Compose Material 3 · Room 本地书库 · SAF 持久化文件关联 · 原生 PdfRenderer / EPUB / DOCX / XLSX / CBZ / 代码解析引擎。
              </p>
            </div>

            <div className="p-4 rounded-xl border border-[var(--paper-border)] bg-[var(--paper-surface)]/60">
              <div className="flex items-center gap-2 font-medium text-[var(--paper-ink)] mb-1.5">
                <Volume2 className="w-4 h-4 text-[var(--paper-accent)]" />
                后台与锁屏 TTS 听书
              </div>
              <p className="text-xs leading-relaxed">
                基于 Android 原生 TextToSpeech 与 Media3 MediaSessionService，支持熄屏后台播放、通知栏与锁屏控制、语速/音调调节及定时睡眠。
              </p>
            </div>
          </div>

          <div className="p-4 rounded-xl border border-[var(--paper-border)] bg-[var(--paper-bg)]">
            <div className="flex items-center gap-2 font-medium text-[var(--paper-ink)] mb-2">
              <GitBranch className="w-4 h-4 text-[var(--paper-accent)]" />
              推送至 GitHub 自动编译 APK 步骤
            </div>
            <ol className="list-decimal pl-5 space-y-2 text-xs sm:text-sm">
              <li>
                将当前整个项目仓库推送至您的 GitHub 仓库（<code>main</code> 或 <code>master</code> 分支）。
              </li>
              <li>
                仓库根目录已内置 <code>.github/workflows/build-android.yml</code> 工作流，推送后会自动安装 JDK 17、Android SDK 35 与 Gradle 8.10.2。
              </li>
              <li>
                构建完成后，在 GitHub 仓库的 <strong>Actions</strong> 页面即可直接下载 <strong>suye-reader-debug-apk</strong> 与 <strong>suye-reader-release-apk</strong> 安装包。
              </li>
              <li>
                如需为 Release APK 自动签名，只需在 GitHub 仓库 Settings → Secrets 中添加 <code>ANDROID_KEYSTORE_BASE64</code>、<code>KEYSTORE_PASSWORD</code>、<code>KEY_ALIAS</code>、<code>KEY_PASSWORD</code> 四个密钥。
              </li>
            </ol>
          </div>

          <div className="flex items-center gap-2 text-xs text-[var(--paper-subtle)]">
            <FileCode2 className="w-4 h-4 shrink-0" />
            <span>
              当前页面为高保真交互预览版，您可以直接拖放本地文档体验所有格式解析与浏览器语音朗读。
            </span>
          </div>
        </div>

        <div className="mt-6 pt-4 border-t border-[var(--paper-border)] flex justify-end">
          <button
            type="button"
            onClick={onClose}
            className="min-h-[44px] px-5 py-2 rounded-xl bg-[var(--paper-accent)] text-[var(--paper-accent-ink)] text-sm font-medium hover:opacity-90 transition-opacity"
          >
            我知道了
          </button>
        </div>
      </div>
    </div>
  );
}
