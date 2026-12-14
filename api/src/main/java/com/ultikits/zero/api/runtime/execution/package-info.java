/**
 * The execution-context API: explicit global, asynchronous, region and entity scheduling with
 * context-bound result chains.
 *
 * <p>{@link com.ultikits.zero.api.runtime.execution.ExecutionService} is the entry point. It is
 * obtained from {@code Zero#executors()}, from {@code Platform#execution()} or by constructor
 * injection. The service returns an {@link com.ultikits.zero.api.runtime.execution.Executor} per
 * context rather than switching behaviour automatically: {@code global()} is the Paper main thread
 * or the Folia global region thread, {@code region(...)} owns a chunk, {@code entity(...)} follows
 * one entity and {@code async()} is a worker pool. An entity or region executor grants ownership of
 * that entity or chunk only. Cross-region state, global state, repositories and signals keep their
 * own contracts.
 *
 * <p>There is deliberately no {@code main()} executor and no blocking {@code join()}. Folia has no
 * single main thread, and blocking the global thread can deadlock the server. {@link
 * com.ultikits.zero.api.runtime.execution.Execution} reports results through callbacks; use {@code
 * thenOn(...)} to return to a target context.
 *
 * <p>Audience: plugin authors. Lifecycle: the service is owned by one {@code Zero} instance; {@code
 * Zero.close()} cancels its outstanding tasks, and later submissions fail with {@code ZERO-5002}.
 * Thread affinity: obtaining the service, creating an executor and scheduling are {@code CALLER};
 * actions run on the context the executor represents. Entity and region executors always queue
 * work; {@code isCurrent()} is an informational ownership query, not an inline-execution
 * opportunity. API status: experimental.
 *
 * @since 0.9.0
 */
package com.ultikits.zero.api.runtime.execution;
