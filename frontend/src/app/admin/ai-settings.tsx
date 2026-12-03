"use client";

import { useState, type FormEvent } from "react";
import { api } from "@/lib/browser-api";
import { PanelFeedback } from "./panel-utils";
import { mutationError, useResource, type AdminActions } from "./use-resource";

type Model = {
  id: number;
  name: string;
  provider: "deepseek" | "openai-compatible";
  baseUrl: string;
  modelName: string;
  apiKeyConfigured: boolean;
  revision: number;
};

type Settings = {
  enabled: boolean;
  activeModelId: number | null;
  revision: number;
  models: Model[];
  serviceConfigured: boolean;
  autoApprove: boolean;
};

const path = "admin/ai-settings";
const providers = { deepseek: "DeepSeek", "openai-compatible": "OpenAI 兼容接口" };

const testErrors = {
  AUTH_FAILED: "供应商拒绝了鉴权，请检查 API Key 和模型访问权限。",
  RATE_LIMITED: "供应商限制了请求频率，请稍后再试。",
  QUOTA_EXCEEDED: "供应商账户余额或配额不足。",
  NOT_FOUND: "供应商找不到请求的接口或模型，请检查 API 基址和模型名称。",
  INVALID_REQUEST: "供应商拒绝了请求，请检查模型名称和结构化输出支持。",
  UNREACHABLE: "审核服务无法连接模型 API，请检查 API 基址和网络出口。",
  INVALID_OUTPUT: "模型已响应，但返回的结果不符合审核所需的结构化格式。",
  TIMEOUT: "模型响应超时，请稍后再试。",
  UPSTREAM_ERROR: "模型服务暂不可用，请稍后再试。",
} as const;

type ModelTest = { status: "OK" | keyof typeof testErrors; durationMs: number };

export function AiSettingsPanel({ onExpired, notify }: AdminActions) {
  const [revision, setRevision] = useState(0);
  const { data, error } = useResource<Settings>(path, revision, onExpired);
  const reload = () => setRevision((value) => value + 1);

  return (
    <section className="surface admin-panel" aria-labelledby="ai-settings-heading">
      <div className="panel-header">
        <h2 id="ai-settings-heading">AI 审核设置</h2>
        <button className="button button-secondary button-small" type="button" onClick={reload}>重新加载</button>
      </div>
      {data ? <AiSettingsList initial={data} onExpired={onExpired} notify={notify} />
        : <PanelFeedback error={error} onRetry={reload} />}
    </section>
  );
}

function AiSettingsList({ initial, notify, onExpired }: { initial: Settings } & AdminActions) {
  const [settings, setSettings] = useState(initial);
  const [editing, setEditing] = useState<"new" | number | null>(null);
  const [deleting, setDeleting] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const active = settings.models.find((model) => model.id === settings.activeModelId);
  const locked = busy || editing !== null || deleting !== null;

  async function update(method: "PATCH" | "DELETE", target: string, message: string, data?: unknown) {
    if (busy) return;
    setBusy(true);
    setError("");
    try {
      setSettings(await api<Settings>(target, { method, data }));
      setDeleting(null);
      notify(message);
    } catch (error) {
      setError(mutationError(error, onExpired));
    } finally {
      setBusy(false);
    }
  }

  function changePolicy(enabled: boolean, activeModelId: number | null, message: string) {
    void update("PATCH", path, message, { enabled, activeModelId, revision: settings.revision });
  }

  function startEdit(model: "new" | number) {
    setError("");
    setEditing(model);
  }

  const editor = {
    settings,
    onExpired,
    onCancel: () => setEditing(null),
    onSaved: (next: Settings) => {
      setSettings(next);
      notify(editing === "new" ? "模型配置已新增。" : "模型配置已更新。");
      setEditing(null);
    },
  };

  return (
    <>
      <label className="ai-settings-toggle">
        <input type="checkbox" checked={settings.enabled}
          disabled={locked || (!settings.enabled && (!settings.serviceConfigured || !active?.apiKeyConfigured))}
          onChange={(event) => {
            const enabled = event.currentTarget.checked;
            changePolicy(enabled, settings.activeModelId, enabled ? "已启用 AI 审核。" : "已关闭 AI 审核。");
          }} />启用 AI 审核
      </label>
      <p className="optional">{!settings.serviceConfigured
        ? "审核服务的内部连接尚未配置。可以先保存模型参数。"
        : settings.autoApprove ? "当前部署允许符合条件的申请自动发布。" : "影子审核模式，最终由管理员决定是否发布。"}</p>
      {!active && <p className="optional">请先选择当前模型，再启用 AI 审核。</p>}
      {active && !active.apiKeyConfigured && <p className="optional">请为当前模型配置 API Key，再启用 AI 审核。</p>}
      {error && <p className="message error-message ai-settings-error" role="alert">{error}</p>}
      <div className="panel-header ai-models-heading">
        <h3 id="ai-models-heading">模型配置</h3>
        <button className="button button-secondary button-small" type="button" disabled={locked}
          onClick={() => startEdit("new")}>新增模型</button>
      </div>
      {editing === "new" && <AiModelForm {...editor} />}
      {settings.models.length === 0 && editing !== "new" && <p className="optional">暂无模型配置。</p>}
      <ul className="admin-list ai-models" aria-labelledby="ai-models-heading">
        {settings.models.map((model) => {
          const isActive = active?.id === model.id;
          return (
            <li className="ai-model" key={model.id}>
              <div className="ai-model-row">
                <div>
                  <div className="ai-model-title">
                    <strong>{model.name}</strong>
                    {isActive && <span className="ai-model-current">当前模型</span>}
                  </div>
                  <p className="optional">{providers[model.provider]} · {model.modelName} · {model.apiKeyConfigured ? "已配置 API Key" : "缺少 API Key"}</p>
                  <p className="optional">{model.baseUrl}</p>
                </div>
                <div className="form-actions">
                  {!isActive && <button className="button button-secondary button-small" type="button" disabled={locked}
                    onClick={() => changePolicy(settings.enabled, model.id, `已切换到「${model.name}」。`)}>设为当前</button>}
                  <button className="button button-secondary button-small" type="button" disabled={locked}
                    onClick={() => startEdit(model.id)}>修改</button>
                  <button className="button button-secondary button-small" type="button" disabled={locked}
                    onClick={() => { setError(""); setDeleting(model.id); }}>删除</button>
                </div>
              </div>
              {editing === model.id && <AiModelForm {...editor} model={model} />}
              {deleting === model.id && (
                <div className="withdraw-confirm">
                  <p>确认删除「{model.name}」及其 API Key？{isActive && settings.enabled && "删除后将关闭 AI 审核。"}
                    {isActive && !settings.enabled && "删除后需要重新选择当前模型。"}</p>
                  <div className="form-actions">
                    <button type="button" className="button button-danger button-small" disabled={busy}
                      onClick={() => void update("DELETE",
                        `${path}/models/${model.id}?revision=${model.revision}&settingsRevision=${settings.revision}`,
                        isActive && settings.enabled ? "当前模型已删除，AI 审核已关闭。" : "模型配置已删除。")}>确认删除</button>
                    <button type="button" className="button button-secondary button-small" disabled={busy}
                      onClick={() => setDeleting(null)}>取消</button>
                  </div>
                </div>
              )}
            </li>
          );
        })}
      </ul>
    </>
  );
}

function AiModelForm({ model, settings, onSaved, onCancel, onExpired }: {
  model?: Model;
  settings: Settings;
  onSaved: (settings: Settings) => void;
  onCancel: () => void;
  onExpired: () => void;
}) {
  const [clearKey, setClearKey] = useState(false);
  const [busy, setBusy] = useState<"save" | "test" | null>(null);
  const [error, setError] = useState("");
  const [testResult, setTestResult] = useState<ModelTest | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const submitter = (event.nativeEvent as SubmitEvent).submitter;
    const testing = submitter instanceof HTMLButtonElement && submitter.value === "test";
    const form = new FormData(event.currentTarget);
    setError("");
    setTestResult(null);
    setBusy(testing ? "test" : "save");
    try {
      const draft = {
        name: String(form.get("name") ?? "").trim(),
        provider: form.get("provider"),
        baseUrl: String(form.get("baseUrl") ?? "").trim(),
        modelName: String(form.get("modelName") ?? "").trim(),
        apiKey: String(form.get("apiKey") ?? "").trim() || undefined,
        clearApiKey: clearKey,
        modelId: model?.id,
        revision: model?.revision,
      };
      if (testing) {
        setTestResult(await api<ModelTest>(`${path}/test`, { method: "POST", data: draft }));
      } else {
        const modelsPath = `${path}/models`;
        onSaved(await api<Settings>(model ? `${modelsPath}/${model.id}` : modelsPath, {
          method: model ? "PATCH" : "POST",
          data: draft,
        }));
      }
    } catch (error) {
      setError(mutationError(error, onExpired));
    } finally {
      setBusy(null);
    }
  }

  return (
    <form className="review-form" onSubmit={submit} onChange={() => setTestResult(null)}
      aria-label={model ? "修改模型" : "新增模型"}>
      <div className="field">
        <label htmlFor="ai-profile-name">配置名称</label>
        <input name="name" id="ai-profile-name" maxLength={120} required disabled={!!busy}
          placeholder="例如 DeepSeek 审核" defaultValue={model?.name} />
      </div>
      <div className="field">
        <label htmlFor="ai-provider">模型供应商</label>
        <select name="provider" id="ai-provider" defaultValue={model?.provider ?? "deepseek"} disabled={!!busy}>
          {Object.entries(providers).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </div>
      <div className="field">
        <label htmlFor="ai-base-url">API 基址</label>
        <input name="baseUrl" id="ai-base-url" type="url" maxLength={2048} required disabled={!!busy}
          placeholder="https://api.deepseek.com" defaultValue={model?.baseUrl} />
      </div>
      <div className="field">
        <label htmlFor="ai-model-name">模型名称</label>
        <input name="modelName" id="ai-model-name" maxLength={120} required disabled={!!busy}
          placeholder="deepseek-flash" defaultValue={model?.modelName} />
      </div>
      <div className="field">
        <label htmlFor="ai-api-key">API Key</label>
        <input name="apiKey" id="ai-api-key" type="password" autoComplete="new-password" maxLength={512}
          disabled={!!busy || clearKey} aria-describedby="ai-api-key-hint" />
        <p className="optional" id="ai-api-key-hint">{model?.apiKeyConfigured
          ? "密钥已设置。供应商和 API 基址保持原值时，留空会保留此密钥。"
          : "测试连通性或用此模型审核前，请填写密钥。"}</p>
      </div>
      {model?.apiKeyConfigured && !(settings.enabled && settings.activeModelId === model.id) && <label className="ai-settings-toggle">
        <input type="checkbox" checked={clearKey} disabled={!!busy}
          onChange={(event) => setClearKey(event.currentTarget.checked)} />清除已保存的密钥
      </label>}
      {error && <p className="message error-message" role="alert">{error}</p>}
      {testResult && (testResult.status === "OK"
        ? <p className="message success-message" role="status">
          连接成功，模型已返回有效的结构化结果（{(testResult.durationMs / 1000).toFixed(1)} 秒）。
        </p>
        : <p className="message error-message" role="alert">{testErrors[testResult.status]}</p>)}
      <div className="form-actions">
        <button className="button button-primary button-small" type="submit" value="save" disabled={!!busy}>
          {busy === "save" ? "正在保存…" : "保存模型"}
        </button>
        <button className="button button-secondary button-small" type="submit" value="test"
          disabled={!!busy || !settings.serviceConfigured}>
          {busy === "test" ? "正在测试…" : "测试连通性"}
        </button>
        <button className="button button-secondary button-small" type="button" onClick={onCancel} disabled={!!busy}>取消</button>
      </div>
    </form>
  );
}
