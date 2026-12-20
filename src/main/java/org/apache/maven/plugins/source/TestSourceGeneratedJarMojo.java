/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.source;

import javax.inject.Inject;
import javax.inject.Named;

import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.project.MavenProjectHelper;
import org.codehaus.plexus.archiver.jar.JarArchiver;

/**
 * Bundles test sources into a JAR after running the build lifecycle up to and including
 * the <code>generate-test-sources</code> phase.
 *
 * <p>The forked lifecycle also runs <code>compile</code>. Use <code>source:test-jar</code>
 * to package existing test sources without compiling the project.
 * For a lifecycle binding, use <code>source:test-jar-no-fork</code>.</p>
 *
 * @since 2.2
 */
@Mojo(name = "generated-test-jar", defaultPhase = LifecyclePhase.PACKAGE, threadSafe = true)
@Execute(phase = LifecyclePhase.GENERATE_TEST_SOURCES)
public class TestSourceGeneratedJarMojo extends TestSourceJarNoForkMojo {
    @Inject
    public TestSourceGeneratedJarMojo(MavenProjectHelper projectHelper, @Named("jar") JarArchiver jarArchiver) {
        super(projectHelper, jarArchiver);
    }
}
