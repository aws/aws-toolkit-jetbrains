// Copyright 2021 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.services.caws

import com.intellij.openapi.application.PathManager
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.testFramework.DisposableRule
import com.intellij.testFramework.runInEdtAndWait
import org.jetbrains.yaml.schema.YamlJsonSchemaHighlightingInspection
import org.junit.Rule
import org.junit.Test
import software.aws.toolkit.jetbrains.utils.rules.JavaCodeInsightTestFixtureRule
import software.aws.toolkit.jetbrains.utils.rules.openFile
import software.aws.toolkits.jetbrains.utils.loadRemoteJsonSchemas

class DevFileSchemaProviderFactoryTest {
    @Rule
    @JvmField
    val projectRule = JavaCodeInsightTestFixtureRule()

    @Rule
    @JvmField
    val disposableRule = DisposableRule()

    @Test
    fun testSchemaIsApplied() {
        VfsRootAccess.allowRootAccess(disposableRule.disposable, PathManager.getSystemPath(), PathManager.getPluginsPath())
        val yamlJsonSchemaHighlightingInspection = YamlJsonSchemaHighlightingInspection()
        val fixture = projectRule.fixture

        try {
            fixture.enableInspections(yamlJsonSchemaHighlightingInspection)

            fixture.openFile(
                "devfile.yaml",
                """
                <warning descr="Schema validation: Missing required property 'schemaVersion'"> </warning>
                """.trimIndent()
            )

            loadRemoteJsonSchemas(projectRule.project, fixture.file.virtualFile, disposableRule.disposable)

            runInEdtAndWait {
                fixture.checkHighlighting()
            }
        } finally {
            fixture.disableInspections(yamlJsonSchemaHighlightingInspection)
        }
    }
}
