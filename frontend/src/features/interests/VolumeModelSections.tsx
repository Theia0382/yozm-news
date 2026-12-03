import { useQueryClient } from "@tanstack/react-query";
import { type FormEvent, useState } from "react";
import { Link } from "react-router";
import { requestFailedText } from "@/features/account/accountTexts";
import {
  INTEREST_MODEL_QUERY_KEY,
  INTEREST_VOLUME_QUERY_KEY,
  type InterestModel,
  type InterestVolume,
  useInterestModel,
  useInterestVolume,
} from "@/features/interests/interestQueries";
import {
  attempt,
  type FormProps,
  type Message,
} from "@/features/interests/interestSectionHelpers";
import { Notice, Section } from "@/features/interests/interestSectionParts";
import {
  BIG_SLOTS_HELP_TEXT,
  BIG_SLOTS_OFF_TEXT,
  CANDIDATE_VOLUME_HELP_TEXT,
  type CandidateVolume,
  candidateVolumeNames,
  MODEL_SECTION_ID,
  modelReasonTexts,
  REASONING_EFFORT_HELP_TEXT,
  type ReasoningEffort,
  reasoningEffortNames,
  SUMMARY_LENGTH_HELP_TEXT,
  type SummaryLength,
  summaryLengthNames,
  VOLUME_SECTION_ID,
} from "@/features/interests/interestTexts";
import { providers } from "@/features/keys/keyTexts";
import { SETTINGS_KEYS_PATH } from "@/features/settings/settingsTexts";
import { useApiClient } from "@/shared/api/client";
import { Button } from "@/shared/ui/button";

// 다이제스트 분량 · 모델 절 — 설정의 다이제스트 탭이 그린다. 저장은 관심 설정 처리기(/api/interests/volume · model · effort)다.

/** 다이제스트 분량 절 — 최대 후보 수 · 큰 화제 수 · 요약 길이(docs/specs/user.md user-R56) */
export function VolumeSection() {
  const volume = useInterestVolume();
  const [message, setMessage] = useState<Message | null>(null);
  return (
    <Section id={VOLUME_SECTION_ID} title="다이제스트 분량">
      {volume.isPending && <p className="text-muted-foreground">읽는 중…</p>}
      {volume.isError && <p role="alert">분량을 읽지 못했습니다.</p>}
      {volume.data && (
        <VolumeForm
          key={JSON.stringify(volume.data)}
          data={volume.data}
          setMessage={setMessage}
        />
      )}
      <Notice message={message} />
    </Section>
  );
}

function VolumeForm({ data, setMessage }: FormProps<InterestVolume>) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const [volume, setVolume] = useState<CandidateVolume>(data.volume);
  const [customCount, setCustomCount] = useState(
    String(data.customCount ?? data.countRange.min),
  );
  const [bigSlots, setBigSlots] = useState(String(data.bigSlots));
  const [summaryLength, setSummaryLength] = useState<SummaryLength>(
    data.summaryLength,
  );
  const [busy, setBusy] = useState(false);
  const custom = volume === "CUSTOM";

  function save(event: FormEvent) {
    event.preventDefault();
    void attempt(setBusy, setMessage, async () => {
      const { data: saved, response } = await client.PUT(
        "/api/interests/volume",
        {
          body: {
            volume,
            customCount: custom ? Number(customCount) : null,
            bigSlots: Number(bigSlots),
            summaryLength,
          },
        },
      );
      if (!response.ok || !saved) {
        return { tone: "alert", text: requestFailedText(response.status) };
      }
      switch (saved.result) {
        case "SAVED":
          await queryClient.invalidateQueries({
            queryKey: INTEREST_VOLUME_QUERY_KEY,
          });
          return { tone: "status", text: "다이제스트 분량을 저장했습니다." };
        case "COUNT_OUT_OF_RANGE": {
          const range = saved.range ?? data.countRange;
          return {
            tone: "alert",
            text: `직접 입력한 후보 수는 ${range.min} ~ ${range.max}건이어야 합니다.`,
          };
        }
        case "BIG_SLOTS_OUT_OF_RANGE": {
          const range = saved.range ?? data.bigSlotRange;
          return {
            tone: "alert",
            text: `큰 화제 수는 ${range.min} ~ ${range.max}개여야 합니다.`,
          };
        }
      }
      const unknown: never = saved.result;
      return {
        tone: "alert",
        text: `알 수 없는 결과입니다: ${String(unknown)}`,
      };
    });
  }

  return (
    <form onSubmit={save} className="max-w-sm space-y-4">
      <fieldset className="space-y-2" aria-describedby="candidate-volume-help">
        <legend className="text-sm">최대 후보 수</legend>
        {data.presets.map((preset) => (
          <label
            key={preset.volume}
            className="flex items-center gap-2 text-sm"
          >
            <input
              type="radio"
              name="candidateVolume"
              value={preset.volume}
              checked={volume === preset.volume}
              onChange={() => setVolume(preset.volume)}
            />
            {candidateVolumeNames[preset.volume]} ({preset.count}건)
          </label>
        ))}
        <label className="flex items-center gap-2 text-sm">
          <input
            type="radio"
            name="candidateVolume"
            value="CUSTOM"
            checked={custom}
            onChange={() => setVolume("CUSTOM")}
          />
          {candidateVolumeNames.CUSTOM}
        </label>
        <label className="block space-y-1 pl-6">
          <span className="text-sm">
            {`직접 입력한 후보 수 (${data.countRange.min} ~ ${data.countRange.max}건)`}
          </span>
          <input
            type="number"
            name="customCount"
            required={custom}
            disabled={!custom}
            min={data.countRange.min}
            max={data.countRange.max}
            step={1}
            value={customCount}
            onChange={(event) => setCustomCount(event.target.value)}
            className="w-full rounded-md border border-input bg-background px-2 py-1"
          />
        </label>
        <p id="candidate-volume-help" className="text-sm text-muted-foreground">
          {CANDIDATE_VOLUME_HELP_TEXT}
        </p>
      </fieldset>
      <div className="space-y-1">
        <label className="block space-y-1">
          <span className="text-sm">
            {`큰 화제 수 (${data.bigSlotRange.min} ~ ${data.bigSlotRange.max}개)`}
          </span>
          <input
            type="number"
            name="bigSlots"
            required
            min={data.bigSlotRange.min}
            max={data.bigSlotRange.max}
            step={1}
            value={bigSlots}
            aria-describedby="big-slots-help"
            onChange={(event) => setBigSlots(event.target.value)}
            className="w-full rounded-md border border-input bg-background px-2 py-1"
          />
        </label>
        <p id="big-slots-help" className="text-sm text-muted-foreground">
          {BIG_SLOTS_HELP_TEXT} {BIG_SLOTS_OFF_TEXT}
        </p>
      </div>
      <fieldset className="space-y-2" aria-describedby="summary-length-help">
        <legend className="text-sm">요약 길이</legend>
        {data.summaryLengths.map((length) => (
          <label key={length} className="flex items-center gap-2 text-sm">
            <input
              type="radio"
              name="summaryLength"
              value={length}
              checked={summaryLength === length}
              onChange={() => setSummaryLength(length)}
            />
            {summaryLengthNames[length]}
          </label>
        ))}
        <p id="summary-length-help" className="text-sm text-muted-foreground">
          {SUMMARY_LENGTH_HELP_TEXT}
        </p>
      </fieldset>
      <Button type="submit" disabled={busy}>
        분량 저장
      </Button>
    </form>
  );
}

/** 모델 절 — 쓸 모델과 추론 강도(docs/specs/user.md user-R51 · R59). 키가 없으면 키 등록을 안내한다 */
export function ModelSection() {
  const model = useInterestModel();
  const [message, setMessage] = useState<Message | null>(null);
  return (
    <Section id={MODEL_SECTION_ID} title="모델">
      {model.isPending && <p className="text-muted-foreground">읽는 중…</p>}
      {model.isError && <p role="alert">모델을 읽지 못했습니다.</p>}
      {model.data && (
        <ModelForm
          key={JSON.stringify(model.data)}
          data={model.data}
          setMessage={setMessage}
        />
      )}
      {model.data && (
        <EffortForm
          key={`effort-${model.data.effort}`}
          data={model.data}
          setMessage={setMessage}
        />
      )}
      <Notice message={message} />
    </Section>
  );
}

/** 추론 강도 — 고른 모델 · 키와 무관하게 저장한다 */
function EffortForm({ data, setMessage }: FormProps<InterestModel>) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const [effort, setEffort] = useState<ReasoningEffort>(data.effort);
  const [busy, setBusy] = useState(false);

  function save(event: FormEvent) {
    event.preventDefault();
    void attempt(setBusy, setMessage, async () => {
      const { data: saved, response } = await client.PUT(
        "/api/interests/effort",
        { body: { effort } },
      );
      if (!response.ok || !saved) {
        return { tone: "alert", text: requestFailedText(response.status) };
      }
      await queryClient.invalidateQueries({
        queryKey: INTEREST_MODEL_QUERY_KEY,
      });
      return { tone: "status", text: "추론 강도를 저장했습니다." };
    });
  }

  return (
    <form onSubmit={save} className="max-w-sm space-y-3">
      <fieldset className="space-y-2" aria-describedby="reasoning-effort-help">
        <legend className="text-sm">추론 강도</legend>
        {data.efforts.map((value) => (
          <label key={value} className="flex items-center gap-2 text-sm">
            <input
              type="radio"
              name="reasoningEffort"
              value={value}
              checked={effort === value}
              onChange={() => setEffort(value)}
            />
            {reasoningEffortNames[value]}
          </label>
        ))}
        <p id="reasoning-effort-help" className="text-sm text-muted-foreground">
          {REASONING_EFFORT_HELP_TEXT}
        </p>
      </fieldset>
      <Button type="submit" disabled={busy}>
        추론 강도 저장
      </Button>
    </form>
  );
}

function modelValue(model: { provider: string; id: string }): string {
  return `${model.provider}:${model.id}`;
}

function ModelForm({ data, setMessage }: FormProps<InterestModel>) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const [choice, setChoice] = useState(() =>
    data.chosen ? modelValue(data.chosen) : "",
  );
  const [busy, setBusy] = useState(false);

  if (data.choosable.length === 0) {
    return (
      <p className="text-sm">
        LLM 키를 등록하면 그 공급자의 모델을 고를 수 있습니다.{" "}
        <Link to={SETTINGS_KEYS_PATH} className="underline">
          LLM 키 등록하기
        </Link>
      </p>
    );
  }

  function save(event: FormEvent) {
    event.preventDefault();
    const picked = data.choosable.find((model) => modelValue(model) === choice);
    if (!picked) {
      setMessage({ tone: "alert", text: "모델을 골라 주세요." });
      return;
    }
    void attempt(setBusy, setMessage, async () => {
      const { data: saved, response } = await client.PUT(
        "/api/interests/model",
        { body: { provider: picked.provider, modelId: picked.id } },
      );
      if (!response.ok || !saved) {
        return { tone: "alert", text: requestFailedText(response.status) };
      }
      switch (saved.result) {
        case "SAVED":
          await queryClient.invalidateQueries({
            queryKey: INTEREST_MODEL_QUERY_KEY,
          });
          return { tone: "status", text: "모델을 저장했습니다." };
        case "PROVIDER_WITHOUT_KEY":
          return {
            tone: "alert",
            text: "그 공급자에 등록한 키가 없습니다. 키를 먼저 등록해 주세요.",
          };
        case "MODEL_NOT_ALLOWED":
          await queryClient.invalidateQueries({
            queryKey: INTEREST_MODEL_QUERY_KEY,
          });
          return {
            tone: "alert",
            text: "이 인스턴스에서 고를 수 없는 모델입니다. 목록을 다시 읽었습니다.",
          };
      }
      const unknown: never = saved.result;
      return {
        tone: "alert",
        text: `알 수 없는 결과입니다: ${String(unknown)}`,
      };
    });
  }

  return (
    <form onSubmit={save} className="max-w-sm space-y-3">
      {data.reason !== "CHOSEN" && (
        <p role="note" className="text-sm">
          {modelReasonTexts[data.reason]}{" "}
          {data.effective
            ? `지금은 ${providers[data.effective.provider].name}의 ${data.effective.id} 모델을 씁니다.`
            : "지금은 쓸 모델이 없어 다이제스트를 만들지 못합니다."}
        </p>
      )}
      <label className="block space-y-1">
        <span className="text-sm">쓸 모델</span>
        <select
          name="model"
          value={choice}
          onChange={(event) => setChoice(event.target.value)}
          className="w-full rounded-md border border-input bg-background px-2 py-1"
        >
          <option value="">고르세요</option>
          {data.choosable.map((model) => (
            <option key={modelValue(model)} value={modelValue(model)}>
              {providers[model.provider].name} · {model.id}
            </option>
          ))}
        </select>
      </label>
      <Button type="submit" disabled={busy}>
        모델 저장
      </Button>
    </form>
  );
}
