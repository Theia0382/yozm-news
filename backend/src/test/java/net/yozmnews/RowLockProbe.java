package net.yozmnews;

import static net.yozmnews.Latches.awaitQuietly;

import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 시험 도우미 — 한 트랜잭션이 행 잠금 · 표 잠금을 쥔 동안 다른 연결의 {@code NOWAIT} 문장이 잠금 때문에 바로 실패하는지 본다.
 * <p>
 * 잠금 모드는 그 모드와만 충돌하는 문장으로 가른다. {@code FOR KEY SHARE} 는 {@code FOR UPDATE} 하고만 충돌하고, {@code FOR NO KEY
 * UPDATE} 는 {@code FOR SHARE} 이상과 충돌하며 {@code FOR KEY SHARE} 와는 충돌하지 않는다. 표 잠금은
 * {@code LOCK TABLE … IN <모드> MODE NOWAIT} 로 같은 방법으로 가른다. 잠금 때문에 실패한 문장은 SQLState
 * {@code 55P03}(lock_not_available)이다. 부르는 시험은 행을 커밋해야 다른 연결이 보므로 시험 트랜잭션 밖에서 돈다.
 */
public final class RowLockProbe {

	/** 잠금 때문에 바로 실패한 문장의 SQLState */
	private static final String LOCK_NOT_AVAILABLE = "55P03";

	private final TransactionTemplate transaction;

	private final JdbcClient jdbc;

	public RowLockProbe(PlatformTransactionManager transactionManager, JdbcClient jdbc) {
		this.transaction = new TransactionTemplate(Objects.requireNonNull(transactionManager, "transactionManager"));
		this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
	}

	/**
	 * {@code holder} 를 다른 스레드의 트랜잭션에서 부르고 그 트랜잭션을 열어 둔 채 {@code checks} 를 이 스레드에서 돌린 뒤, 보유 트랜잭션을
	 * 커밋한다.
	 * @param holder 잠금을 잡는 호출 — 예외를 던지면 그 예외로 실패한다
	 * @param checks 잠금을 쥔 동안의 확인 — 보통 {@link #blocked} 를 부른다
	 */
	public <T> T whileHolding(Runnable holder, Supplier<T> checks) {
		CountDownLatch locked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CompletableFuture<Void> holding = CompletableFuture.runAsync(() -> this.transaction.executeWithoutResult(status -> {
			holder.run();
			locked.countDown();
			awaitQuietly(release);
		}));
		try {
			if (!awaitLocked(locked, holding)) {
				if (holding.isDone()) {
					holding.join();
				}
				throw new IllegalStateException("보유 트랜잭션이 30초 안에 잠금을 잡지 못했다");
			}
			return checks.get();
		}
		finally {
			release.countDown();
			holding.orTimeout(30, TimeUnit.SECONDS).join();
		}
	}

	/**
	 * 새 트랜잭션에서 {@code sql} 을 낸다.
	 * @return 잠금 때문에 바로 실패했으면(SQLState {@code 55P03}) 참, 문장이 성공했으면 거짓
	 * @throws DataAccessException 잠금 밖의 이유로 실패했을 때
	 */
	public boolean blocked(String sql, Map<String, ?> params) {
		return blockedBy(() -> this.jdbc.sql(sql).params(params).query().listOfRows());
	}

	/**
	 * 새 트랜잭션에서 결과 행이 없는 잠금 문장(보통 {@code LOCK TABLE … NOWAIT})을 낸다.
	 * @return 잠금 때문에 바로 실패했으면(SQLState {@code 55P03}) 참, 문장이 성공했으면 거짓
	 * @throws DataAccessException 잠금 밖의 이유로 실패했을 때
	 */
	public boolean tableBlocked(String lockStatement) {
		return blockedBy(() -> this.jdbc.sql(lockStatement).update());
	}

	private boolean blockedBy(Runnable statement) {
		try {
			this.transaction.executeWithoutResult(status -> statement.run());
			return false;
		}
		catch (DataAccessException ex) {
			if (ex.getMostSpecificCause() instanceof SQLException cause && LOCK_NOT_AVAILABLE.equals(cause.getSQLState())) {
				return true;
			}
			throw ex;
		}
	}

	/** 잠금을 잡았다는 신호를 30초까지 기다린다 — 그 전에 보유 트랜잭션이 끝나면(실패) 거짓 */
	private static boolean awaitLocked(CountDownLatch locked, CompletableFuture<Void> holding) {
		try {
			for (int waited = 0; waited < 300; waited++) {
				if (locked.await(100, TimeUnit.MILLISECONDS)) {
					return true;
				}
				if (holding.isDone()) {
					return false;
				}
			}
			return false;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

}
