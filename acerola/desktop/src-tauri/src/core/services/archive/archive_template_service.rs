use sqlx::SqlitePool;

use crate::{
    data::{
        models::archive::archive_template::{ArchiveTemplate, SortType},
        repositories::archive::archive_template_repo::ArchiveTemplateRepository,
    },
    infra::{
        error::ComicError,
        pattern::template::validator::{validate_chapter_template, validate_volume_template},
    },
};

/// Service responsible for CRUD of user-defined naming templates.
/// All pattern validation and parsing stays in the `infra::pattern` layer — this
/// service only orchestrates persistence and the business rules around it (label
/// uniqueness and protecting the default templates from removal).
pub struct ArchiveTemplateService {
    repo: ArchiveTemplateRepository,
}

impl ArchiveTemplateService {
    pub fn new(pool: SqlitePool) -> Self {
        Self { repo: ArchiveTemplateRepository::new(pool) }
    }

    /// Lists every template (system defaults + user-created), with the defaults
    /// always on top to make clear they are the unchangeable reference.
    pub async fn list_templates(&self) -> Result<Vec<ArchiveTemplate>, ComicError> {
        let mut templates = self.repo.base.find_all().await?;
        templates
            .sort_by(|a, b| b.is_default.cmp(&a.is_default).then_with(|| a.label.cmp(&b.label)));
        Ok(templates)
    }

    /// Creates a new user template, validating the pattern with the same rules used
    /// by the scanner (`validate_chapter_template`/`validate_volume_template`) before
    /// persisting, so a broken pattern never gets into the database.
    pub async fn create_template(
        &self, label: String, pattern: String, sort_type: SortType,
    ) -> Result<ArchiveTemplate, ComicError> {
        let label = label.trim().to_string();
        let pattern = pattern.trim().to_string();

        if label.is_empty() {
            return Err(ComicError::InvalidRequest("Template name cannot be empty.".into()));
        }

        match sort_type {
            SortType::Chapter => validate_chapter_template(&pattern),
            SortType::Volume => validate_volume_template(&pattern),
        }
        .map_err(|err| ComicError::InvalidRequest(err.to_string()))?;

        let id = self.repo.base.get_next_id().await?;
        let template =
            ArchiveTemplate { id, label, pattern, sort_type, is_default: false, priority: 0 };

        Ok(self.repo.base.insert(&template).await?)
    }

    /// Removes a user-created template. Default templates (`is_default`) can never be
    /// removed here — this guarantee is what keeps the parser always with a known
    /// fallback, regardless of what the user creates or deletes.
    pub async fn delete_template(&self, id: i64) -> Result<(), ComicError> {
        let templates = self.repo.base.find_all().await?;
        let target =
            templates.iter().find(|template| template.id == id).ok_or(ComicError::NotFound)?;

        if target.is_default {
            return Err(ComicError::InvalidRequest("Default templates cannot be deleted.".into()));
        }

        Ok(self.repo.base.delete(id).await?)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::tests::utils::setup_test_db::setup_test_db_with_seeds;

    async fn setup() -> ArchiveTemplateService {
        ArchiveTemplateService::new(setup_test_db_with_seeds().await)
    }

    #[tokio::test]
    async fn lists_default_templates_before_user_templates() {
        let service = setup().await;
        service
            .create_template("AAA".into(), "AAA {chapter}.{extension}".into(), SortType::Chapter)
            .await
            .unwrap();

        let templates = service.list_templates().await.unwrap();

        let (user, defaults) = templates.split_last().unwrap();
        assert_eq!(user.label, "AAA");
        assert!(defaults.iter().all(|template| template.is_default));
        assert!(defaults.windows(2).all(|pair| pair[0].label <= pair[1].label));
    }

    #[tokio::test]
    async fn create_trims_the_input_and_never_marks_it_as_default() {
        let service = setup().await;

        let created = service
            .create_template("  Tome  ".into(), "  Tome {volume}  ".into(), SortType::Volume)
            .await
            .unwrap();

        assert_eq!(created.label, "Tome");
        assert_eq!(created.pattern, "Tome {volume}");
        assert_eq!(created.sort_type, SortType::Volume);
        assert!(!created.is_default);
    }

    #[tokio::test]
    async fn create_rejects_invalid_input_without_persisting_it() {
        let service = setup().await;
        let before = service.list_templates().await.unwrap().len();

        let cases = [
            ("   ", "Ch. {chapter}.{extension}", SortType::Chapter),
            ("No extension", "Ch. {chapter}", SortType::Chapter),
            ("Wrong type", "Ch. {chapter}.{extension}", SortType::Volume),
        ];
        for (label, pattern, sort_type) in cases {
            let result = service.create_template(label.into(), pattern.into(), sort_type).await;
            assert!(matches!(result, Err(ComicError::InvalidRequest(_))), "accepted {label:?}");
        }

        assert_eq!(service.list_templates().await.unwrap().len(), before);
    }

    #[tokio::test]
    async fn create_rejects_a_duplicated_label() {
        let service = setup().await;

        let result = service
            .create_template("Vol. 01".into(), "Vol. {volume}".into(), SortType::Volume)
            .await;

        assert!(matches!(result, Err(ComicError::AlreadyExists)));
    }

    #[tokio::test]
    async fn delete_removes_only_user_templates() {
        let service = setup().await;
        let created = service
            .create_template("Mine".into(), "Mine {chapter}.{extension}".into(), SortType::Chapter)
            .await
            .unwrap();
        let before = service.list_templates().await.unwrap().len();

        let default_result = service.delete_template(-1).await;
        assert!(matches!(default_result, Err(ComicError::InvalidRequest(_))));
        assert!(matches!(service.delete_template(999).await, Err(ComicError::NotFound)));
        assert_eq!(service.list_templates().await.unwrap().len(), before);

        service.delete_template(created.id).await.unwrap();

        let remaining = service.list_templates().await.unwrap();
        assert_eq!(remaining.len(), before - 1);
        assert!(remaining.iter().all(|template| template.id != created.id));
    }
}
