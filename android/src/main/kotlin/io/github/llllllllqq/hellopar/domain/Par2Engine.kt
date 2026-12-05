// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.llllllllqq.hellopar.domain

interface Par2Engine {
    suspend fun create(
        request: CreateRequest,
        onEvent: (EngineEvent) -> Unit,
    ): OpResult

    suspend fun verify(
        request: VerifyRequest,
        onEvent: (EngineEvent) -> Unit,
    ): OpResult

    suspend fun repair(
        request: RepairRequest,
        onEvent: (EngineEvent) -> Unit,
    ): OpResult

    fun cancel()
}
