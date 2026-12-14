/*
 * Copyright 2019-2026 Ossum Inc.
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.ossuminc.riddl.utils

import scala.concurrent.duration.{DurationInt, FiniteDuration}
import scala.scalajs.js.annotation.JSExportTopLevel

/** The common options available to any pass. Common options occur before the command name on the
  * <code>riddlc</code> command line
  *
  * @param showTimes
  *   Controls whether pass timing is printed out
  * @param showIncludeTimes
  *   Controls whether include processing timing is printed out
  * @param verbose
  *   Controls whether verbose steps taken are printed out (useful to implementors of riddlc)
  * @param dryRun
  *   Controls whether everything should be done except the requested action (useful with verbose)
  * @param quiet
  *   Controls whether riddlc should not print anything out but just do the requested action
  *   (opposite of dryRun)
  * @param showWarnings
  *   Controls whether any warnings, of any kind, are printed out
  * @param showMissingWarnings
  *   Controls whether any missing Warnings are printed out
  * @param showStyleWarnings
  *   Controls whether any style Warnings are printed out
  * @param showUsageWarnings
  *   Controls whether any usage Warnings are printed out
  * @param showCompletenessWarnings
  *   Controls whether any completeness Warnings are printed out
  * @param showTipMessages
  *   Controls whether any AI helper tip messages are printed out
  * @param showAdvisories
  *   Controls whether advisories are printed out. An advisory is not a warning -- it reports a
  *   structural fact consistent with the model and inconsistent with what the declaration usually
  *   means -- so this switch is independent of `showWarnings` (Reid, 2026-09-12). Trailing and
  *   defaulted because the case class is positionally constructed by `CommonOptionsHelper`.
  * @param showInfoMessages
  *   Controls whether any informative messages are printed out
  * @param debug
  *   Controls whether debug output should be printed out (this goes into the iterative data that
  *   verbose doesn't print)
  * @param sortMessagesByLocation
  *   When set to true, the messages put out will be sorted by their location in the model (file,
  *   line, column)
  * @param groupMessagesByKind
  *   When set to true, the messages put out will be grouped by their kind and sorted with the most
  *   severe first.
  * @param noANSIMessages
  *   When set to true, ANSI coloring is not used in the output
  * @param maxParallelParsing
  *   Provides the maximum number of threads to use when parsing in parallel. The default is the
  *   number of CPU cores on the machine the program is running on.
  * @param maxIncludeWait
  *   Provides the maximum amount of time that the parser should wait for a parallel include to
  *   finish processing. The default is 5 seconds.
  * @param warningsAreFatal
  *   When set to true, any warnings are handled as if they were errors and terminate riddlc with a
  *   non-zero status
  * @param autoGenerateBAST
  *   When set to true, automatically generate .bast files next to .riddl files after successful
  *   parsing. The .bast files serve as a cache (like Python's .pyc files) - if the .bast is newer
  *   than the .riddl, it will be loaded instead of parsing the .riddl file.
  * @param showMessageIds
  *   Render each diagnostic's stable rule id beside its severity, rustc-style
  *   (`[error] [saga-no-timeout] ...`). ON by default -- the id is what lets a consumer filter,
  *   suppress or fix a diagnostic without matching prose. `--no-msg-ids` turns it off and restores
  *   the previous output exactly.
  * @param provideTips
  *   When set to true, the remediation `suggestion` carried by each
  *   [[com.ossuminc.riddl.language.Messages.Message]] is retained and included in the message's
  *   formatted output. When false (the default), suggestions are stripped so normal output stays
  *   concise. This is the generic replacement for the former AIHelperPass: any pass may attach a
  *   suggestion to a message and it surfaces only when this option is enabled (e.g. `riddlc
  *   --provide-tips ...` or `riddlc advise ...`).
  * @param checkFigmaDrift
  *   A42. When set to true, `figma "<fileKey>" node "<nodeId>"` references are checked against the
  *   Figma REST API: a referenced node that the API does not know about is an error, and a frame
  *   whose name does not correspond to the annotated definition's name is a warning. Default FALSE,
  *   and deliberately so — the check needs network access and a `FIGMA_TOKEN`, and an offline,
  *   unconfigured or air-gapped build must be unaffected by it. With the flag off, no request is
  *   ever made and no message is ever produced.
  * @param showAdvisories
  *   Show Advisory messages, which are gated by this switch alone (not by `showWarnings`).
  * @param commandTimeout
  *   How long a riddlc command waits for its work to finish before giving up. `None` (the default)
  *   keeps each command's own limit -- 10 seconds for `validate`, `parse`, `advise` and `flatten`,
  *   30 for `dump`, 60 for `find` -- so nothing changes unless it is set. A large model on a slow
  *   machine can need more: reactive-bbq exceeded 10 seconds on a CI Native runner (2026-12-08).
  *   Set with `--timeout=<seconds>` or HOCON `timeout = 2.minutes`.
  */
@JSExportTopLevel("CommonOptions")
case class CommonOptions(
  showTimes: Boolean = false,
  showIncludeTimes: Boolean = false,
  verbose: Boolean = false,
  dryRun: Boolean = false,
  quiet: Boolean = false,
  showWarnings: Boolean = true,
  showMissingWarnings: Boolean = true,
  showStyleWarnings: Boolean = true,
  showUsageWarnings: Boolean = true,
  showCompletenessWarnings: Boolean = true,
  showTipMessages: Boolean = true,
  showInfoMessages: Boolean = true,
  debug: Boolean = false,
  sortMessagesByLocation: Boolean = false,
  groupMessagesByKind: Boolean = false,
  noANSIMessages: Boolean = false,
  maxParallelParsing: Int = Runtime.getRuntime.availableProcessors,
  maxIncludeWait: FiniteDuration = 10.second,
  warningsAreFatal: Boolean = false,
  autoGenerateBAST: Boolean = false,
  provideTips: Boolean = false,
  showMessageIds: Boolean = true,
  checkFigmaDrift: Boolean = false,
  showAdvisories: Boolean = true,
  commandTimeout: Option[FiniteDuration] = None
) {

  /** The time a command waits for its work: `commandTimeout` when set, else the command's own. */
  def timeoutOr(default: FiniteDuration): FiniteDuration = commandTimeout.getOrElse(default)

  // The 2.9.0 shape, without `commandTimeout`, kept for binary compatibility within 2.x (MiMa
  // against 2.9.0): a consumer compiled against the 24-argument `copy(...)` still links. Remove at
  // 3.0 (BACKLOG [5.10]). As for `AST.SendStatement`, there is deliberately NO 24-argument
  // secondary CONSTRUCTOR: `@JSExportTopLevel` exports every constructor and Scala.js cannot tell
  // it from the primary; `build.sbt` filters exactly that one.
  def copy(
    showTimes: Boolean,
    showIncludeTimes: Boolean,
    verbose: Boolean,
    dryRun: Boolean,
    quiet: Boolean,
    showWarnings: Boolean,
    showMissingWarnings: Boolean,
    showStyleWarnings: Boolean,
    showUsageWarnings: Boolean,
    showCompletenessWarnings: Boolean,
    showTipMessages: Boolean,
    showInfoMessages: Boolean,
    debug: Boolean,
    sortMessagesByLocation: Boolean,
    groupMessagesByKind: Boolean,
    noANSIMessages: Boolean,
    maxParallelParsing: Int,
    maxIncludeWait: FiniteDuration,
    warningsAreFatal: Boolean,
    autoGenerateBAST: Boolean,
    provideTips: Boolean,
    showMessageIds: Boolean,
    checkFigmaDrift: Boolean,
    showAdvisories: Boolean
  ): CommonOptions =
    CommonOptions(
      showTimes, showIncludeTimes, verbose, dryRun, quiet, showWarnings,
      showMissingWarnings, showStyleWarnings, showUsageWarnings, showCompletenessWarnings,
      showTipMessages, showInfoMessages, debug, sortMessagesByLocation,
      groupMessagesByKind, noANSIMessages, maxParallelParsing, maxIncludeWait,
      warningsAreFatal, autoGenerateBAST, provideTips, showMessageIds, checkFigmaDrift,
      showAdvisories,
      commandTimeout
    )
}

@JSExportTopLevel("CommonOptions$")
object CommonOptions {

  /** The 2.9.0 24-argument `apply`, kept for binary compatibility within 2.x. Remove at 3.0. */
  def apply(
    showTimes: Boolean,
    showIncludeTimes: Boolean,
    verbose: Boolean,
    dryRun: Boolean,
    quiet: Boolean,
    showWarnings: Boolean,
    showMissingWarnings: Boolean,
    showStyleWarnings: Boolean,
    showUsageWarnings: Boolean,
    showCompletenessWarnings: Boolean,
    showTipMessages: Boolean,
    showInfoMessages: Boolean,
    debug: Boolean,
    sortMessagesByLocation: Boolean,
    groupMessagesByKind: Boolean,
    noANSIMessages: Boolean,
    maxParallelParsing: Int,
    maxIncludeWait: FiniteDuration,
    warningsAreFatal: Boolean,
    autoGenerateBAST: Boolean,
    provideTips: Boolean,
    showMessageIds: Boolean,
    checkFigmaDrift: Boolean,
    showAdvisories: Boolean
  ): CommonOptions =
    new CommonOptions(
      showTimes, showIncludeTimes, verbose, dryRun, quiet, showWarnings,
      showMissingWarnings, showStyleWarnings, showUsageWarnings, showCompletenessWarnings,
      showTipMessages, showInfoMessages, debug, sortMessagesByLocation,
      groupMessagesByKind, noANSIMessages, maxParallelParsing, maxIncludeWait,
      warningsAreFatal, autoGenerateBAST, provideTips, showMessageIds, checkFigmaDrift,
      showAdvisories,
      None
    )

  def empty: CommonOptions = CommonOptions()
  def default: CommonOptions = CommonOptions()
  def noANSIMessages: CommonOptions = CommonOptions(noANSIMessages = true)
  def noWarnings: CommonOptions = empty.copy(showWarnings = false)
  def noMinorWarnings: CommonOptions = empty.copy(
    showMissingWarnings = false,
    showStyleWarnings = false,
    showUsageWarnings = false
  )
}
