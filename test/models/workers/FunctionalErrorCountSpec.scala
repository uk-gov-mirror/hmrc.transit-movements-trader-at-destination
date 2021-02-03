/*
 * Copyright 2021 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package models.workers

import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.Json

class FunctionalErrorCountSpec extends AnyFreeSpec with Matchers {

  "FunctionalErrorCount" - {
    val testFile = List(
      FunctionalErrorCount(Some(3), Some("Something Special"), 3),
      FunctionalErrorCount(Some(6), Some("Something with Six"), 2),
      FunctionalErrorCount(Some(4), Some("Invalid2"), 1),
      FunctionalErrorCount(Some(4), Some("Invalid"), 4),
      FunctionalErrorCount(None, None, 2)
    )

    "should parse a sequence to json" in {
      Json.toJson(testFile) mustBe Json.parse(
        """[
          | { "errorType": 3, "errorPointer": "Something Special", "count": 3 },
          | { "errorType": 6, "errorPointer": "Something with Six", "count": 2 },
          | { "errorType": 4, "errorPointer": "Invalid2", "count": 1 },
          | { "errorType": 4, "errorPointer": "Invalid", "count": 4 },
          | { "count": 2 }
          |]""".stripMargin
      )
    }

    "should parse an individual FunctionalErrorCount to json" in {
      Json.toJson(FunctionalErrorCount(Some(4), Some("Invalid"), 4)) mustBe Json.parse(
        """{ "errorType": 4, "errorPointer": "Invalid", "count": 4 }""".stripMargin
      )
    }

    "should read a FunctionalErrorCount from json" in {
      Json.fromJson[FunctionalErrorCount](Json.parse("""
          |{"errorType": 24, "errorPointer": "Hello", "count": 67}
          |""".stripMargin)).get mustBe FunctionalErrorCount(Some(24), Some("Hello"), 67)
    }

    "should convert to human readable string if error pointer and type are set" in {
      FunctionalErrorCount(Some(4), Some("Invalid"), 4).toString mustBe "[ Error Type: 4, Error Pointer: Invalid, Total: 4 ]"
    }
    "should convert to human readable string if error pointer and type are not set" in {
      FunctionalErrorCount(None, None, 4).toString mustBe "[ Error Type: NotPresent, Error Pointer: NotPresent, Total: 4 ]"
    }
  }
}
