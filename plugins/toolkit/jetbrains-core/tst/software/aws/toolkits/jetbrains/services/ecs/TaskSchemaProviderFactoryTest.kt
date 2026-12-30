// Copyright 2019 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.services.ecs

import com.intellij.openapi.application.PathManager
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.runInEdtAndWait
import com.jetbrains.jsonSchema.impl.inspections.JsonSchemaComplianceInspection
import org.junit.Rule
import org.junit.Test
import software.aws.toolkit.jetbrains.utils.rules.JavaCodeInsightTestFixtureRule
import software.aws.toolkit.jetbrains.utils.rules.openFile
import software.aws.toolkits.jetbrains.utils.loadRemoteJsonSchemas

class TaskSchemaProviderFactoryTest {
    @Rule
    @JvmField
    val projectRule = JavaCodeInsightTestFixtureRule()

    @Rule
    @JvmField
    val disposableRule = DisposableRule()

    @Test
    fun testSchemaIsApplied() {
        VfsRootAccess.allowRootAccess(disposableRule.disposable, PathManager.getSystemPath(), PathManager.getPluginsPath())

        val fixture = projectRule.fixture

        val jsonSchemaComplianceInspection = JsonSchemaComplianceInspection()
        try {
            fixture.enableInspections(jsonSchemaComplianceInspection)

            fixture.openFile(
                "ecs-task-def.json",
                """
                <warning descr="Missing required properties 'containerDefinitions', 'family'">{}</warning>
                """.trimIndent()
            )

            loadRemoteJsonSchemas(projectRule.project, fixture.file.virtualFile, disposableRule.disposable)

            runInEdtAndWait {
                fixture.checkHighlighting()
            }
        } finally {
            fixture.disableInspections(jsonSchemaComplianceInspection)
        }
    }
}
