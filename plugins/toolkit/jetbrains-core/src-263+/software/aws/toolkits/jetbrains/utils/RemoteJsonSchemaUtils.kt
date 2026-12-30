// Copyright 2026 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.utils

import com.intellij.openapi.vfs.VirtualFile

/**
 * Schema file for a remote JSON schema provider. Null, so the JSON plugin downloads and caches the schema from the provider's getRemoteSource().
 */
@Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
fun remoteJsonSchemaFile(url: String): VirtualFile? = null
