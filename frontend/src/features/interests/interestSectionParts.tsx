import type { ReactNode } from "react";
import type { Message } from "@/features/interests/interestSectionHelpers";

// 관심 설정 데이터의 절 부품 — 관심 설정 화면과 설정의 다이제스트 탭이 함께 쓴다.

export function Section({
  id,
  title,
  children,
}: {
  id: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section className="space-y-3" aria-labelledby={id}>
      <h2 id={id} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

export function Notice({ message }: { message: Message | null }) {
  if (!message) {
    return null;
  }
  return (
    <p
      role={message.tone}
      className={message.tone === "alert" ? "text-destructive" : undefined}
    >
      {message.text}
    </p>
  );
}
