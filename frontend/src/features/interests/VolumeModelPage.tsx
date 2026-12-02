import { Link } from "react-router";
import {
  useInterestModel,
  useInterestVolume,
} from "@/features/interests/interestQueries";
import {
  useRefreshSessionOnUnauthorized,
  useScrollToHashWhenLoaded,
} from "@/features/interests/interestSectionHelpers";
import {
  ModelSection,
  VolumeSection,
} from "@/features/interests/VolumeModelSections";
import { PRIVACY_PATH } from "@/features/privacy/privacyTexts";

/**
 * 설정의 다이제스트 탭 — 다이제스트 분량(docs/specs/user.md user-R56)과 모델 · 추론 강도(user-R51 · R59). 절마다 저장하고 키가 없어도 쓴다.
 * 주소에 절의 id(`#settings-model` 등)가 있으면 두 조회가 끝난 뒤 그 절로 내려간다. 틀과 제목은 설정 틀이 그린다.
 */
export function VolumeModelPage() {
  const volume = useInterestVolume();
  const model = useInterestModel();
  useRefreshSessionOnUnauthorized(volume.error, model.error);
  useScrollToHashWhenLoaded(!volume.isPending && !model.isPending);

  return (
    <div className="space-y-8">
      <VolumeSection />
      <ModelSection />
      <p className="text-sm">
        <Link to={PRIVACY_PATH} className="underline">
          저장하는 것과 LLM 공급자에게 보내는 것
        </Link>
      </p>
    </div>
  );
}
