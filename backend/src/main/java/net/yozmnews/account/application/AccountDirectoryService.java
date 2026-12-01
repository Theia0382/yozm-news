package net.yozmnews.account.application;

import java.util.List;
import java.util.Objects;

import net.yozmnews.account.AccountDirectory;
import net.yozmnews.account.domain.account.Account;
import net.yozmnews.account.domain.account.AccountIds;
import net.yozmnews.account.domain.account.AccountRepository;
import net.yozmnews.account.domain.account.AccountRole;
import net.yozmnews.account.domain.account.AccountStatus;
import net.yozmnews.platform.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link AccountDirectory} 의 구현 — 계정 저장소와 계정 ID 목록만 읽는다. docs/specs/account.md §4 · account-R37
 * <p>
 * 쓰지 않는다. 역할 애너테이션이 없어 두 역할 모두에서 켜진다.
 */
@Service
class AccountDirectoryService implements AccountDirectory {

	private final AccountRepository accounts;

	private final AccountIds ids;

	AccountDirectoryService(AccountRepository accounts, AccountIds ids) {
		this.accounts = Objects.requireNonNull(accounts, "accounts");
		this.ids = Objects.requireNonNull(ids, "ids");
	}

	@Override
	@Transactional(readOnly = true)
	public boolean exists(UserId user) {
		return this.accounts.existsById(Objects.requireNonNull(user, "user").value());
	}

	@Override
	@Transactional(readOnly = true)
	public boolean active(UserId user) {
		return this.accounts.findById(Objects.requireNonNull(user, "user").value()).filter(Account::active).isPresent();
	}

	@Override
	@Transactional(readOnly = true)
	public List<UserId> activeAdmins() {
		return this.ids.idsByRoleAndStatus(AccountRole.ADMIN, AccountStatus.ACTIVE);
	}

	@Override
	@Transactional(readOnly = true)
	public List<UserId> page(long afterUserId, int limit) {
		return this.ids.idsAfter(afterUserId, checked(limit));
	}

	@Override
	@Transactional(readOnly = true)
	public List<UserId> activePage(long afterUserId, int limit) {
		return this.ids.idsAfterWithStatus(afterUserId, AccountStatus.ACTIVE, checked(limit));
	}

	private static int checked(int limit) {
		if (limit < 1 || limit > MAX_PAGE) {
			throw new IllegalArgumentException("쪽 크기는 1 ~ " + MAX_PAGE + " 이어야 한다: " + limit);
		}
		return limit;
	}

}
