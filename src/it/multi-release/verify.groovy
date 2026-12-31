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


import java.util.jar.JarFile

new JarFile(new File(basedir, 'target/multi-release-1.0-SNAPSHOT-sources.jar')).withCloseable { jar ->
    def sources = jar.entries().findAll { it.name.endsWith('.java') }.collectEntries {
        [it.name, jar.getInputStream(it).text.contains('java17') ? 17 : 9]
    }
    assert sources == ['org/example/App.java': 9, 'META-INF/versions/17/org/example/App.java': 17]
}

// the sources are where the compiler puts the classes
assert new File(basedir, 'target/classes/org/example/App.class').isFile()
assert new File(basedir, 'target/classes/META-INF/versions/17/org/example/App.class').isFile()
