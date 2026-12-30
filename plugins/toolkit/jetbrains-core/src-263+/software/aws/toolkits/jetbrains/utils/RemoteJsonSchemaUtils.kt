// Copyright 2026 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.utils

import com.intellij.openapi.vfs.VirtualFile

/**
 * Schema file for a remote JSON schema provider. From 2026.3 the JSON plugin loads remote schemas from its own download cache,
 * using the provider's getRemoteSource(), and only when getSchemaFile() is null.
 * An HttpVirtualFile returned here is read before its download ends and then stays "missing" for the session, so the schema never applies.
 */
@Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
fun remoteJsonSchemaFile(url: String): VirtualFile? = null
