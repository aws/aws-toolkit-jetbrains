// Copyright 2026 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.utils

import com.intellij.openapi.vfs.VirtualFile
import com.jetbrains.jsonSchema.remote.JsonFileResolver

/**
 * Schema file for a remote JSON schema provider. Before 2026.3 the JSON plugin downloads it through the returned HttpVirtualFile.
 */
fun remoteJsonSchemaFile(url: String): VirtualFile? = JsonFileResolver.urlToFile(url)
