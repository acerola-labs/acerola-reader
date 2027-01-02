use serde::{Deserialize, Serialize};
use serde_json::json;

#[derive(Serialize, Deserialize, Debug)]
pub struct AnilistResponse<T> {
    pub data: T,
}

#[derive(Serialize, Deserialize, Debug)]
pub struct AnilistSearchData {
    #[serde(rename = "Page")]
    pub page: AnilistPage,
}

#[derive(Serialize, Deserialize, Debug)]
pub struct AnilistPage {
    pub media: Vec<AnilistMedia>,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistMedia {
    pub id: i32,
    pub title: AnilistTitle,
    #[serde(default)]
    pub description: Option<String>,
    #[serde(default)]
    pub status: Option<String>,
    #[serde(default)]
    pub staff: Option<AnilistStaff>,
    #[serde(default)]
    pub cover_image: Option<AnilistCoverImage>,
    #[serde(default)]
    pub banner_image: Option<String>,
    #[serde(default)]
    pub average_score: Option<i64>,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistTitle {
    #[serde(default)]
    pub romaji: Option<String>,
    #[serde(default)]
    pub english: Option<String>,
    #[serde(default)]
    pub user_preferred: Option<String>,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistCoverImage {
    #[serde(default)]
    pub large: Option<String>,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistStaff {
    #[serde(default)]
    pub edges: Vec<AnilistStaffEdge>,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistStaffEdge {
    #[serde(default)]
    pub role: String,
    pub node: AnilistStaffNode,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistStaffNode {
    pub name: AnilistStaffName,
}

#[derive(Serialize, Deserialize, Debug, Default, Clone)]
#[serde(rename_all = "camelCase")]
pub struct AnilistStaffName {
    #[serde(default)]
    pub full: String,
}

pub struct AnilistClient {
    client: reqwest::Client,
}

impl AnilistClient {
    pub fn new() -> Self {
        Self {
            client: reqwest::Client::builder()
                .user_agent("AcerolaMangaApp/1.0 (Acerola Desktop)")
                .build()
                .unwrap(),
        }
    }

    // TODO: Check whether using a plain POST instead of a GraphQL client here would be better.
    pub async fn search_manga_by_title(
        &self, title: &str,
    ) -> Result<AnilistResponse<AnilistSearchData>, String> {
        let query = r#"
            query MediaSearch($search: String) {
              Page(page: 1, perPage: 1) {
                media(search: $search, type: MANGA, sort: POPULARITY_DESC) {
                  id
                  title {
                    userPreferred
                    romaji
                    english
                  }
                  description(asHtml: false)
                  status
                  staff(sort: RELEVANCE) {
                    edges {
                      role
                      node {
                        name {
                          full
                        }
                      }
                    }
                  }
                  coverImage {
                    large
                  }
                  bannerImage
                  averageScore
                }
              }
            }
        "#;

        let body = json!({
            "query": query,
            "variables": {
                "search": title
            }
        });

        let response = self
            .client
            .post("https://graphql.anilist.co")
            .json(&body)
            .send()
            .await
            .map_err(|error| format!("Request failed: {}", error))?;

        let status = response.status();
        let response_text =
            response.text().await.map_err(|error| format!("Failed to read response: {}", error))?;

        if !status.is_success() {
            return Err(format!("HTTP error {}: {}", status, response_text));
        }

        serde_json::from_str(&response_text)
            .map_err(|error| format!("JSON decode failed: {}. Response: {}", error, response_text))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn parse(body: &str) -> Result<AnilistResponse<AnilistSearchData>, serde_json::Error> {
        serde_json::from_str(body)
    }

    #[test]
    fn parses_the_camel_case_fields_of_a_search_result() {
        let response = parse(
            r#"{"data":{"Page":{"media":[{
                "id": 30002,
                "title": {"userPreferred": "Berserk", "romaji": "Beruseruku", "english": null},
                "coverImage": {"large": "https://example.invalid/cover.jpg"},
                "bannerImage": "https://example.invalid/banner.jpg",
                "averageScore": 93,
                "staff": {"edges": [{"role": "Story", "node": {"name": {"full": "Kentaro Miura"}}}]}
            }]}}}"#,
        )
        .unwrap();

        let media = &response.data.page.media[0];
        assert_eq!(media.id, 30002);
        assert_eq!(media.title.user_preferred.as_deref(), Some("Berserk"));
        assert_eq!(media.title.english, None);
        assert_eq!(
            media.cover_image.as_ref().and_then(|cover| cover.large.as_deref()),
            Some("https://example.invalid/cover.jpg")
        );
        assert_eq!(media.banner_image.as_deref(), Some("https://example.invalid/banner.jpg"));
        assert_eq!(media.average_score, Some(93));
        let edge = &media.staff.as_ref().unwrap().edges[0];
        assert_eq!((edge.role.as_str(), edge.node.name.full.as_str()), ("Story", "Kentaro Miura"));
    }

    #[test]
    fn accepts_a_result_with_only_the_required_fields_and_an_empty_page() {
        let response = parse(r#"{"data":{"Page":{"media":[{"id":1,"title":{}}]}}}"#).unwrap();
        let media = &response.data.page.media[0];
        assert!(media.description.is_none() && media.staff.is_none());

        let empty = parse(r#"{"data":{"Page":{"media":[]}}}"#).unwrap();
        assert!(empty.data.page.media.is_empty());
    }

    #[test]
    fn rejects_an_error_body_without_data() {
        assert!(parse(r#"{"data":null,"errors":[{"message":"Too Many Requests"}]}"#).is_err());
    }
}
