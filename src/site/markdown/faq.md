---
title: Frequently Asked Questions
---

<!--
Licensed to the Apache Software Foundation (ASF) under one
or more contributor license agreements.  See the NOTICE file
distributed with this work for additional information
regarding copyright ownership.  The ASF licenses this file
to you under the Apache License, Version 2.0 (the
"License"); you may not use this file except in compliance
with the License.  You may obtain a copy of the License at

  http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing,
software distributed under the License is distributed on an
"AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
KIND, either express or implied.  See the License for the
specific language governing permissions and limitations
under the License.
-->

<a id="top"></a>

# Frequently Asked Questions

1. [How can I generate a source jar of the test classes?](#How_can_I_generate_a_source_jar_of_the_test_classes)
1. [Why are the empty directories of my project not in the source jar?](#Why_are_the_empty_directories_of_my_project_not_in_the_source_jar)

<a id="How_can_I_generate_a_source_jar_of_the_test_classes"></a>

### How can I generate a source jar of the test classes?

Run `mvn source:test-jar` to package existing test sources. This goal executes the build lifecycle
through the `generate-sources` phase. It does not execute the
`generate-test-sources` phase. If your project generates test sources during
`generate-test-sources`, run `mvn source:generated-test-jar` instead.

In the POM, use `source:test-jar-no-fork` at `package` to include generated
test sources without repeating earlier lifecycle phases.

<a id="Why_are_the_empty_directories_of_my_project_not_in_the_source_jar"></a>

### Why are the empty directories of my project not in the source jar?

Since version 4.0.0-beta-2, a directory below the source and resource directories is only added to the jar together
with at least one file in or below it. A directory that is empty, or whose files are all excluded, holds no
sources. And as Git does not track empty directories, such a directory used to make a released jar differ from
the one that is rebuilt from a fresh checkout, for example when an IDE had left an empty output directory below
`src/main/java`.
